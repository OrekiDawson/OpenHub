package com.thirtydegreesray.openhub.translation

import com.google.gson.JsonParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class GoogleWebRateLimitException : IOException("免费翻译服务暂时限制请求")

/** 非官方 Google Translate Web 接口，不使用 GitHub 凭据。 */
internal class GoogleWebTranslation(
    private val endpoint: String = "https://translate.googleapis.com/translate_a/single",
    private val minimumIntervalMillis: Long = 1_000,
) {
    private val client = OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
        .callTimeout(20, TimeUnit.SECONDS).build()
    private val mutex = Mutex()
    private var lastRequestNanos = 0L

    suspend fun translate(text: String, targetTag: String): String = mutex.withLock {
        val locale = Locale.forLanguageTag(targetTag)
        require(locale.language.isNotBlank()) { "目标语言无效" }
        val target = if (locale.language == "zh") {
            if (locale.script.equals("Hant", true) || locale.country in setOf("TW", "HK", "MO")) "zh-TW" else "zh-CN"
        } else locale.language
        require(text.isNotBlank()) { "待翻译内容为空" }
        val output = StringBuilder()
        for (part in split(text)) {
            val remaining = minimumIntervalMillis - TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - lastRequestNanos)
            if (lastRequestNanos != 0L && remaining > 0) delay(remaining)
            val url = endpoint.toHttpUrl().newBuilder()
                .addQueryParameter("client", "gtx").addQueryParameter("sl", "auto")
                .addQueryParameter("tl", target).addQueryParameter("dt", "t")
                .addQueryParameter("q", part).build()
            lastRequestNanos = System.nanoTime()
            val response = request(Request.Builder().url(url).build())
            val segments = JsonParser.parseString(response).asJsonArray.get(0).asJsonArray
            val translated = segments.mapNotNull { segment ->
                val value = segment.asJsonArray.get(0)
                if (value.isJsonNull) null else value.asString
            }.joinToString("")
            require(translated.isNotBlank()) { "免费翻译服务未返回译文" }
            output.append(translated)
        }
        output.toString()
    }

    private suspend fun request(request: Request): String = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, error: IOException) {
                if (continuation.isActive) continuation.resumeWithException(error)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val body = response.use {
                        if (it.code == 429) throw GoogleWebRateLimitException()
                        if (!it.isSuccessful) throw IOException("免费翻译服务请求失败")
                        val source = it.body.source()
                        source.request(MAX_RESPONSE_BYTES + 1)
                        if (source.buffer.size > MAX_RESPONSE_BYTES) throw IOException("免费翻译响应过大")
                        source.readUtf8()
                    }
                    if (continuation.isActive) continuation.resume(body)
                } catch (failure: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(failure)
                }
            }
        })
    }

    private fun split(text: String): List<String> {
        val marker = Regex("OPENHUB[0-9a-f]{32}TOKEN[0-9]+END")
        val result = mutableListOf<String>()
        val part = StringBuilder()
        var bytes = 0
        var index = 0
        while (index < text.length) {
            val protectedMarker = if (text.startsWith("OPENHUB", index)) marker.find(text, index)?.takeIf { it.range.first == index } else null
            val end = protectedMarker?.range?.last?.plus(1) ?: (index + Character.charCount(text.codePointAt(index)))
            val unit = text.substring(index, end)
            val size = unit.toByteArray(Charsets.UTF_8).size
            if (bytes + size > MAX_INPUT_BYTES && part.isNotEmpty()) {
                result.add(part.toString())
                part.setLength(0)
                bytes = 0
            }
            part.append(unit)
            bytes += size
            index = end
        }
        if (part.isNotEmpty()) result.add(part.toString())
        return result
    }

    private companion object {
        const val MAX_INPUT_BYTES = 600
        const val MAX_RESPONSE_BYTES = 1_000_000L
    }
}
