package com.thirtydegreesray.openhub.translation

import java.net.URI

data class OpenAiEndpointAddress(
    val origin: String,
    val pathPrefix: String,
) {
    val chatCompletionsPath: String get() = "${pathPrefix.trimStart('/')}/chat/completions"
    val responsesPath: String get() = "${pathPrefix.trimStart('/')}/responses"
    val modelsPath: String get() = "${pathPrefix.trimStart('/')}/models"

    companion object {
        private val versionSegment = Regex("v[0-9]+", RegexOption.IGNORE_CASE)

        internal fun isAllowedLocalHttp(input: String): Boolean = runCatching {
            isLocalHttp(URI(input.trim())) && parse(input, allowLocalHttp = true).origin.startsWith("http://")
        }.getOrDefault(false)

        fun parse(input: String, allowLocalHttp: Boolean = false): OpenAiEndpointAddress {
            val uri = URI(input.trim())
            require(uri.isAbsolute && uri.host != null) { "Base URL 必须是绝对 HTTP(S) 地址" }
            require(uri.scheme.equals("https", ignoreCase = true) || (allowLocalHttp && isLocalHttp(uri))) {
                "翻译服务 Base URL 必须使用 HTTPS"
            }
            require(uri.userInfo == null && uri.query == null && uri.fragment == null) {
                "Base URL 不得包含凭据、查询参数或片段"
            }

            val parts = uri.rawPath.orEmpty().split('/').filter(String::isNotBlank).toMutableList()
            when {
                parts.takeLast(2).map(String::lowercase) == listOf("chat", "completions") -> {
                    repeat(2) { parts.removeAt(parts.lastIndex) }
                }
                parts.lastOrNull()?.equals("responses", ignoreCase = true) == true -> parts.removeAt(parts.lastIndex)
            }
            val deepInfraPrefix = uri.host.removeSuffix(".").equals("api.deepinfra.com", ignoreCase = true)
                && (uri.port == -1 || uri.port == 443) && parts == listOf("v1", "openai")
            val hasVersion = parts.lastOrNull()?.matches(versionSegment) == true || deepInfraPrefix
            if (!hasVersion) {
                parts += "v1"
            }
            val prefix = "/" + parts.joinToString("/")
            val port = if (uri.port == -1) "" else ":${uri.port}"
            return OpenAiEndpointAddress("${uri.scheme.lowercase()}://${uri.host}$port", prefix)
        }

        private fun isLocalHttp(uri: URI): Boolean = uri.scheme.equals("http", ignoreCase = true) &&
            (uri.host.equals("localhost", ignoreCase = true) || uri.host == "127.0.0.1" || uri.host == "::1" || uri.host == "[::1]")
    }
}
