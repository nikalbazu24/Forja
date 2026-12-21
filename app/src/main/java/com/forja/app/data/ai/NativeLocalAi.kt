package com.forja.app.data.ai

import com.forja.app.BuildConfig
import com.forja.app.domain.CoachTopic

/** JNI transport: no HTTP, API key or remote inference path. */
internal object NativeLocalAi {
    val available: Boolean by lazy {
        BuildConfig.FORJA_NATIVE_AI && runCatching { System.loadLibrary("forja_llm") }.isSuccess
    }

    private external fun classifyNative(path: ByteArray, system: ByteArray, message: ByteArray, threads: Int, timeoutMs: Int): String?
    private external fun cancelNative()

    fun classify(path: String, system: String, message: String): CoachTopic? {
        if (!available) return null
        val payload = message.toByteArray(Charsets.UTF_8)
        if (payload.isEmpty() || payload.size > 4000) return null
        val result = classifyNative(
            path.toByteArray(Charsets.UTF_8), system.toByteArray(Charsets.UTF_8), payload,
            Runtime.getRuntime().availableProcessors().coerceIn(1, 4), 45000
        )
        return CoachTopic.parse(result)
    }

    fun cancel() { if (available) cancelNative() }
}
