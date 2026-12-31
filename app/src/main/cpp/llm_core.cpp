#include "llm_core.h"
#include "llama.h"
#include <algorithm>
#include <array>
#include <chrono>
#include <memory>
#include <mutex>
#include <vector>

namespace {
using Clock = std::chrono::steady_clock;
struct Request {
    Clock::time_point deadline;
    const std::atomic<bool> * cancelled;
};
bool aborted(void * data) {
    const auto & r = *static_cast<Request *>(data);
    return Clock::now() >= r.deadline || (r.cancelled && r.cancelled->load());
}
bool progress(float, void * data) { return !aborted(data); }
void quiet_log(enum ggml_log_level, const char *, void *) {}
std::once_flag backend_initialized;
std::mutex generation_mutex;
constexpr int CONTEXT_TOKENS = 1536;
constexpr int OUTPUT_TOKENS = 18;

const std::array<std::string, 14> labels = {
    "ROUTINE", "PROGRESS", "RECOVERY", "NUTRITION", "MOTIVATION",
    "STREAK", "TECHNIQUE", "SCHEDULE", "RESTART", "GREETING",
    "SAFETY_REVIEW", "SAFETY_URGENT", "RESTRICTIVE", "OUT_OF_SCOPE"
};
const char * grammar =
    R"(root ::= "ROUTINE" | "PROGRESS" | "RECOVERY" | "NUTRITION" | "MOTIVATION" | "STREAK" | "TECHNIQUE" | "SCHEDULE" | "RESTART" | "GREETING" | "SAFETY_REVIEW" | "SAFETY_URGENT" | "RESTRICTIVE" | "OUT_OF_SCOPE")";

std::string sanitize_user(std::string s) {
    // Prevent embedded chat-control tokens from impersonating other roles.
    for (size_t pos = 0; (pos = s.find("<|", pos)) != std::string::npos; ++pos) s[pos] = '[';
    for (size_t pos = 0; (pos = s.find("|>", pos)) != std::string::npos; ++pos) s[pos + 1] = ']';
    std::replace(s.begin(), s.end(), '\0', ' ');
    return s;
}
}

std::string forja::classify(const std::string & model_path, const std::string & system,
                            const std::string & message, int threads, int timeout_ms,
                            const std::atomic<bool> * cancelled, const std::string & schema) {
    const int limit = schema.empty() ? OUTPUT_TOKENS : 100;
    if (model_path.empty() || system.empty() || system.size() > 6000 ||
        message.empty() || message.size() > 4000) return {};
    Request req{Clock::now() + std::chrono::milliseconds(std::clamp(timeout_ms, 1000, 60000)), cancelled};
    std::lock_guard<std::mutex> lock(generation_mutex);
    if (aborted(&req)) return {};
    std::call_once(backend_initialized, [] {
        llama_log_set(quiet_log, nullptr);
        llama_backend_init();
    });

    auto mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    mp.progress_callback = progress;
    mp.progress_callback_user_data = &req;
    std::unique_ptr<llama_model, decltype(&llama_model_free)> model(
        llama_model_load_from_file(model_path.c_str(), mp), llama_model_free);
    if (!model || aborted(&req) || llama_model_has_encoder(model.get())) return {};
    const auto * vocab = llama_model_get_vocab(model.get());
    const char * tmpl = llama_model_chat_template(model.get(), nullptr);
    if (!vocab || !tmpl) return {};

    const std::string clean_user = sanitize_user(message);
    llama_chat_message chat[] = {{"system", system.c_str()}, {"user", clean_user.c_str()}};
    std::vector<char> formatted((system.size() + clean_user.size()) * 2 + 512);
    int n = llama_chat_apply_template(tmpl, chat, 2, true, formatted.data(), static_cast<int32_t>(formatted.size()));
    if (n <= 0 || n > 16000) return {};
    if (static_cast<size_t>(n) > formatted.size()) {
        formatted.resize(n + 1);
        n = llama_chat_apply_template(tmpl, chat, 2, true, formatted.data(), static_cast<int32_t>(formatted.size()));
        if (n <= 0 || static_cast<size_t>(n) > formatted.size()) return {};
    }
    std::vector<llama_token> tokens(CONTEXT_TOKENS);
    const int count = llama_tokenize(vocab, formatted.data(), n, tokens.data(),
                                     static_cast<int32_t>(tokens.size()), true, true);
    if (count <= 0 || count + limit >= CONTEXT_TOKENS) return {};
    tokens.resize(count);

    auto cp = llama_context_default_params();
    cp.n_ctx = CONTEXT_TOKENS;
    cp.n_batch = CONTEXT_TOKENS;
    cp.n_ubatch = 256;
    cp.n_threads = std::clamp(threads, 1, 4);
    cp.n_threads_batch = cp.n_threads;
    cp.abort_callback = aborted;
    cp.abort_callback_data = &req;
    cp.no_perf = true;
    std::unique_ptr<llama_context, decltype(&llama_free)> ctx(llama_init_from_model(model.get(), cp), llama_free);
    if (!ctx || aborted(&req)) return {};

    std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)> sampler(
        llama_sampler_chain_init(llama_sampler_chain_default_params()), llama_sampler_free);
    if (!sampler) return {};
    auto * guard = llama_sampler_init_grammar(vocab, schema.empty() ? grammar : schema.c_str(), "root");
    if (!guard) return {};
    llama_sampler_chain_add(sampler.get(), guard);
    auto * greedy = llama_sampler_init_greedy();
    if (!greedy) return {};
    llama_sampler_chain_add(sampler.get(), greedy);

    // Only app-owned grammars reach the sampler.
    auto batch = llama_batch_get_one(tokens.data(), count);
    std::string out;
    for (int i = 0; i < limit && !aborted(&req); ++i) {
        if (llama_decode(ctx.get(), batch) != 0 || aborted(&req)) return {};
        llama_token token = llama_sampler_sample(sampler.get(), ctx.get(), -1);
        if (llama_vocab_is_eog(vocab, token)) break;
        if (token < 0) return {};
        char piece[128];
        const int32_t length = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
        if (length <= 0 || length > static_cast<int32_t>(sizeof(piece))) return {};
        out.append(piece, length);
        if (!schema.empty()) {
            if (out.size() > 512) return {};
            if (out.size() >= 2 && (out.compare(out.size()-2, 2, "}}") == 0 ||
                (out.size() >= 5 && out.compare(out.size()-5, 5, "null}") == 0))) return out;
        } else if (std::find(labels.begin(), labels.end(), out) != labels.end()) return out;
        if (schema.empty() && out.size() > 40) return {};
        // batch points into the token: keep storage alive for the next decode.
        tokens[0] = token;
        batch = llama_batch_get_one(tokens.data(), 1);
    }
    return {};
}
