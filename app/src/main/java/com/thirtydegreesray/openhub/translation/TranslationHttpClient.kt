package com.thirtydegreesray.openhub.translation

import ai.koog.http.client.KoogHttpClient
import ai.koog.http.client.ktor.KtorKoogHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

/** 防止翻译请求及模型发现自动转发到其他端点。 */
internal object TranslationHttpClient {
    val factory: KoogHttpClient.Factory = KtorKoogHttpClient.Factory(
        baseClient = HttpClient(OkHttp) {
            followRedirects = false
            engine {
                config {
                    followRedirects(false)
                    followSslRedirects(false)
                }
            }
        },
    )
}
