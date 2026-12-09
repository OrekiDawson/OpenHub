package com.thirtydegreesray.openhub.translation

import ai.koog.http.client.KoogHttpClient
import ai.koog.http.client.ktor.KtorKoogHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.api.SendingRequest
import io.ktor.client.plugins.api.createClientPlugin
import kotlinx.coroutines.currentCoroutineContext
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

internal class TranslationSendGuard(val verify: suspend () -> Unit) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<TranslationSendGuard>
}

/** 防止翻译请求及模型发现自动转发到其他端点。 */
internal object TranslationHttpClient {
    private val checkConsent = createClientPlugin("TranslationConsent") {
        on(SendingRequest) { _, _ ->
            currentCoroutineContext()[TranslationSendGuard]?.verify?.invoke()
        }
    }

    val factory: KoogHttpClient.Factory = KtorKoogHttpClient.Factory(
        baseClient = HttpClient(OkHttp) {
            followRedirects = false
            install(checkConsent)
            engine {
                config {
                    followRedirects(false)
                    followSslRedirects(false)
                }
            }
        },
    )
}
