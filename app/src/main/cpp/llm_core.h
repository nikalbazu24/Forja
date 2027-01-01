#pragma once
#include <string>
#include <atomic>

namespace forja {
// Returns an empty string on unsupported/invalid model, timeout, cancel or
// parse error. No unbounded/free-form output is exposed by this interface.
std::string classify(const std::string & model_path, const std::string & system,
                     const std::string & message, int threads, int timeout_ms,
                     const std::atomic<bool> * cancelled = nullptr,
                     const std::string & schema = {});
}
