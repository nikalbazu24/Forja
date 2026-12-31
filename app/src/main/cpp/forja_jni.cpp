#include <jni.h>
#include <atomic>
#include <mutex>
#include "llm_core.h"

namespace {
std::atomic<bool> cancel_flag{false};
std::mutex jni_mutex;
std::string bytes(JNIEnv * env, jbyteArray value, jsize max) {
    if (!value) return {};
    const auto len = env->GetArrayLength(value);
    if (len < 1 || len > max) return {};
    std::string s(static_cast<size_t>(len), '\0');
    env->GetByteArrayRegion(value, 0, len, reinterpret_cast<jbyte *>(s.data()));
    return env->ExceptionCheck() ? std::string{} : s;
}
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_forja_app_data_ai_NativeLocalAi_classifyNative(
    JNIEnv * env, jobject, jbyteArray path, jbyteArray system, jbyteArray message, jint threads, jint timeout_ms, jbyteArray schema
) {
    std::lock_guard<std::mutex> lock(jni_mutex);
    cancel_flag.store(false);
    try {
        const auto out = forja::classify(bytes(env, path, 4096), bytes(env, system, 6000),
                                         bytes(env, message, 4000), threads, timeout_ms, &cancel_flag,
                                         bytes(env, schema, 12000));
        if (env->ExceptionCheck()) return nullptr;
        return out.empty() ? nullptr : env->NewStringUTF(out.c_str());
    } catch (...) {
        return nullptr;
    }
}
extern "C" JNIEXPORT void JNICALL
Java_com_forja_app_data_ai_NativeLocalAi_cancelNative(JNIEnv *, jobject) {
    cancel_flag.store(true);
}
