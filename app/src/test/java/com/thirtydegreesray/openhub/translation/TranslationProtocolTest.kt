package com.thirtydegreesray.openhub.translation

import com.sun.net.httpserver.HttpServer
import com.google.gson.JsonParser
import org.junit.Assert.assertThrows
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicInteger

class TranslationProtocolTest {
    @Test
    fun Gemini模型发现翻页且翻译使用原生路径和请求头() = runBlocking {
        val calls = CopyOnWriteArrayList<String>()
        val sentTranslation = AtomicReference<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val uri = exchange.requestURI
            calls.add("${exchange.requestMethod} ${uri.path} ${exchange.requestHeaders.getFirst("x-goog-api-key")}")
            val json = if (exchange.requestMethod == "GET") {
                val parameters = uri.rawQuery.orEmpty()
                check(!parameters.contains("secret-test"))
                when {
                    "pageToken=next" in parameters -> """{"models":[{"name":"models/embed-a","supportedGenerationMethods":["embedContent"]}]}"""
                    else -> """{"models":[{"name":"models/gemini-a","displayName":"Gemini Test","supportedGenerationMethods":["generateContent"],"inputTokenLimit":12345}],"nextPageToken":"next"}"""
                }
            } else {
                check(uri.rawQuery == null)
                sentTranslation.set(exchange.requestBody.bufferedReader(Charsets.UTF_8).use { it.readText() })
                """{"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"thinking","thought":true},{"text":"译文"}]}}],"usageMetadata":{"promptTokenCount":14,"candidatesTokenCount":4}}"""
            }
            val body = json.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val account = TranslationAccount("account", "github", "google-gemini", "local",
                "http://127.0.0.1:${server.address.port}/gateway/v1beta/models", "models/gemini-a",
                TranslationProtocol.GEMINI_NATIVE, "secret", 1, allowLocalHttp = true)
            val models = requireNotNull(KoogModelDiscovery().discover(account, "secret-test".toCharArray()))
            assertEquals(listOf("embed-a", "gemini-a"), models.map { it.id })
            assertEquals(listOf(false, true), models.map { it.supportsTextTranslation })
            assertEquals("Gemini Test", models.last().displayName)
            assertEquals(12345L, models.last().contextLength)
            val provider = KoogTranslationProvider(TranslationSecretStore { "secret-test".toCharArray() },
                InMemoryProtocolCapabilityCache())
            val request = TranslationRequest(account, "Translate me", "en", "zh", 32,
                TranslationSource("github", "test/gemini", TranslationVisibility.PUBLIC))
            assertThrows(CancellationException::class.java) {
                runBlocking { withContext(TranslationSendGuard { throw CancellationException() }) { provider.translate(request) } }
            }
            assertEquals(2, calls.size)
            val result = provider.translate(request)
            assertEquals("译文", result.text)
            assertEquals(14L, result.inputTokens)
            assertEquals(4L, result.outputTokens)
            assertEquals(TranslationProtocol.GEMINI_NATIVE, result.protocol)
            val body = JsonParser.parseString(sentTranslation.get()).asJsonObject
            assertEquals(32, body.getAsJsonObject("generationConfig").get("maxOutputTokens").asInt)
            assertTrue(body.has("systemInstruction"))
            assertTrue(body.get("contents").toString().contains("Translate me"))
            assertTrue(!body.has("tools") && !body.has("toolConfig"))
            assertEquals(listOf("GET /gateway/v1beta/models secret-test", "GET /gateway/v1beta/models secret-test",
                "POST /gateway/v1beta/models/gemini-a:generateContent secret-test"), calls.toList())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `revoked consent stops a request before transport`() {
        val received = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            received.incrementAndGet()
            exchange.sendResponseHeaders(500, -1)
            exchange.close()
        }
        server.start()
        try {
            val account = TranslationAccount(
                id = "account", githubAccountId = "github", providerId = "custom", serviceRegionId = "local",
                baseUrl = "http://127.0.0.1:${server.address.port}/v1", modelName = "model-a",
                protocol = TranslationProtocol.OPENAI_RESPONSES, secretRef = "secret", configVersion = 1,
                allowLocalHttp = true,
            )
            val provider = KoogTranslationProvider(TranslationSecretStore { "test-key".toCharArray() }, InMemoryProtocolCapabilityCache())
            val request = TranslationRequest(account, "test content", "en", "zh", 32,
                TranslationSource("github", "commit/test", TranslationVisibility.PUBLIC))
            org.junit.Assert.assertThrows(CancellationException::class.java) {
                runBlocking {
                    withContext(TranslationSendGuard { throw CancellationException() }) {
                        provider.translate(request)
                    }
                }
            }
            assertEquals(0, received.get())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `model discovery does not follow redirects to another endpoint`() = runBlocking {
        val redirected = CopyOnWriteArrayList<String>()
        val destination = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        destination.createContext("/") { exchange ->
            redirected.add(exchange.requestURI.path)
            exchange.sendResponseHeaders(200, -1)
            exchange.close()
        }
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.responseHeaders.add("Location", "http://127.0.0.1:${destination.address.port}/capture")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        destination.start()
        server.start()
        try {
            val account = TranslationAccount(
                id = "account", githubAccountId = "github", providerId = "custom", serviceRegionId = "local",
                baseUrl = "http://127.0.0.1:${server.address.port}/v1", modelName = "model-a",
                protocol = TranslationProtocol.OPENAI_CHAT_COMPLETIONS, secretRef = "secret", configVersion = 1,
                allowLocalHttp = true,
            )
            org.junit.Assert.assertThrows(Exception::class.java) {
                runBlocking { KoogModelDiscovery().discover(account, "test-key".toCharArray()) }
            }
            assertTrue(redirected.isEmpty())
        } finally {
            server.stop(0)
            destination.stop(0)
        }
    }

    @Test
    fun `translation does not follow redirects to another endpoint`() = runBlocking {
        val redirected = CopyOnWriteArrayList<String>()
        val status = AtomicInteger()
        val destination = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        destination.createContext("/") { exchange ->
            redirected.add(exchange.requestURI.path)
            exchange.sendResponseHeaders(200, -1)
            exchange.close()
        }
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.responseHeaders.add("Location", "http://127.0.0.1:${destination.address.port}/capture")
            exchange.sendResponseHeaders(status.get(), -1)
            exchange.close()
        }
        destination.start()
        server.start()
        try {
            val account = TranslationAccount(
                id = "account", githubAccountId = "github", providerId = "custom", serviceRegionId = "local",
                baseUrl = "http://127.0.0.1:${server.address.port}/v1", modelName = "model-a",
                protocol = TranslationProtocol.OPENAI_CHAT_COMPLETIONS, secretRef = "secret", configVersion = 1,
                allowLocalHttp = true,
            )
            val provider = KoogTranslationProvider(TranslationSecretStore { "test-key".toCharArray() }, InMemoryProtocolCapabilityCache())
            for (code in listOf(301, 302, 303, 307, 308)) {
                status.set(code)
                org.junit.Assert.assertThrows(Exception::class.java) {
                    runBlocking { provider.translate(TranslationRequest(account, "private text", "en", "zh", 32,
                        TranslationSource("github", "repository", TranslationVisibility.PUBLIC))) }
                }
            }
            assertTrue(redirected.isEmpty())
        } finally {
            server.stop(0)
            destination.stop(0)
        }
    }

    @Test
    fun `automatic protocol retries only an explicitly unsupported endpoint`() = runBlocking {
        val paths = CopyOnWriteArrayList<String>()
        val bodies = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            paths.add(exchange.requestURI.path)
            bodies.add(exchange.requestBody.readBytes().toString(Charsets.UTF_8))
            val unsupported = exchange.requestURI.path == "/v1/responses"
            val body = if (unsupported) """{"error":"endpoint /responses not supported"}""" else
                """{"id":"test","object":"chat.completion","created":0,"model":"model-a","choices":[{"index":0,"message":{"role":"assistant","content":"译文"},"finish_reason":"stop"}]}"""
            val bytes = body.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(if (unsupported) 404 else 200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val account = TranslationAccount(
                id = "account", githubAccountId = "github", providerId = "openai", serviceRegionId = "local",
                baseUrl = "http://127.0.0.1:${server.address.port}/v1", modelName = "model-a",
                protocol = TranslationProtocol.OPENAI_AUTO, secretRef = "secret", configVersion = 1,
                allowLocalHttp = true,
            )
            val provider = KoogTranslationProvider(TranslationSecretStore { "test-key".toCharArray() }, InMemoryProtocolCapabilityCache())
            val request = TranslationRequest(account, "用户实际内容", "en", "zh", 32, TranslationSource("github", "repository", TranslationVisibility.PUBLIC))
            assertEquals("译文", provider.translate(request).text)
            assertEquals("译文", provider.translate(request).text)
            assertEquals(listOf("/v1/responses", "/v1/chat/completions", "/v1/chat/completions"), paths.toList())
            assertTrue(bodies.all { it.contains("用户实际内容") })
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `automatic protocol never retries authentication errors`() = runBlocking {
        val paths = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            paths.add(exchange.requestURI.path)
            val body = """{"error":"unauthorized"}""".toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(401, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val account = TranslationAccount(
                id = "account", githubAccountId = "github", providerId = "openai", serviceRegionId = "local",
                baseUrl = "http://127.0.0.1:${server.address.port}/v1", modelName = "model-a",
                protocol = TranslationProtocol.OPENAI_AUTO, secretRef = "secret", configVersion = 1,
                allowLocalHttp = true,
            )
            val provider = KoogTranslationProvider(TranslationSecretStore { "test-key".toCharArray() }, InMemoryProtocolCapabilityCache())
            org.junit.Assert.assertThrows(Exception::class.java) {
                runBlocking { provider.translate(TranslationRequest(account, "hello", "en", "zh", 32, TranslationSource("github", "repository", TranslationVisibility.PUBLIC))) }
            }
            assertEquals(listOf("/v1/responses"), paths.toList())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `automatic protocol does not retry model errors that mention the endpoint`() = runBlocking {
        val paths = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            paths.add(exchange.requestURI.path)
            val body = """{"error":"model not found on endpoint /v1/responses"}""".toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(404, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val account = TranslationAccount(
                id = "account", githubAccountId = "github", providerId = "openai", serviceRegionId = "local",
                baseUrl = "http://127.0.0.1:${server.address.port}/v1", modelName = "model-a",
                protocol = TranslationProtocol.OPENAI_AUTO, secretRef = "secret", configVersion = 1, allowLocalHttp = true,
            )
            val provider = KoogTranslationProvider(TranslationSecretStore { "test-key".toCharArray() }, InMemoryProtocolCapabilityCache())
            org.junit.Assert.assertThrows(Exception::class.java) {
                runBlocking { provider.translate(TranslationRequest(account, "hello", "en", "zh", 32,
                    TranslationSource("github", "repository", TranslationVisibility.PUBLIC))) }
            }
            assertEquals(listOf("/v1/responses"), paths.toList())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `anthropic messages use configured endpoint and separate key`() = runBlocking {
        val path = AtomicReference<String>()
        val key = AtomicReference<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            path.set(exchange.requestURI.path)
            key.set(exchange.requestHeaders.getFirst("x-api-key"))
            val body = """{"id":"msg-test","type":"message","role":"assistant","content":[{"type":"text","text":"译文"}],"model":"model-a","stop_reason":"end_turn","usage":{"input_tokens":1,"output_tokens":1}}""".toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val account = TranslationAccount(
                id = "account", githubAccountId = "github", providerId = "custom", serviceRegionId = "local",
                baseUrl = "http://127.0.0.1:${server.address.port}", modelName = "model-a",
                protocol = TranslationProtocol.ANTHROPIC_MESSAGES, secretRef = "secret",
                configVersion = 1, allowLocalHttp = true,
            )
            val provider = KoogTranslationProvider(TranslationSecretStore { "anthropic-test-key".toCharArray() }, InMemoryProtocolCapabilityCache())
            assertEquals("译文", provider.translate(TranslationRequest(account, "hello", "en", "zh", 32, TranslationSource("github", "repository", TranslationVisibility.PUBLIC))).text)
            assertEquals("/v1/messages", path.get())
            assertEquals("anthropic-test-key", key.get())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `openai chat and model discovery use configured endpoint`() = runBlocking {
        val paths = CopyOnWriteArrayList<String>()
        val authorizations = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            paths.add(exchange.requestURI.path)
            authorizations.add(exchange.requestHeaders.getFirst("Authorization").orEmpty())
            val response = when (exchange.requestURI.path) {
                "/v1/models" -> """{"object":"list","data":[{"id":"model-a","object":"model","created":0,"owned_by":"test"}]}"""
                "/v1/chat/completions" -> """{"id":"test","object":"chat.completion","created":0,"model":"model-a","choices":[{"index":0,"message":{"role":"assistant","content":"译文"},"finish_reason":"stop"}]}"""
                else -> "{}"
            }.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        server.start()
        try {
            val account = TranslationAccount(
                id = "account", githubAccountId = "github", providerId = "custom", serviceRegionId = "local",
                baseUrl = "http://127.0.0.1:${server.address.port}/v1", modelName = "model-a",
                protocol = TranslationProtocol.OPENAI_CHAT_COMPLETIONS, secretRef = "secret",
                configVersion = 1, allowLocalHttp = true,
            )
            val models = KoogModelDiscovery().discover(account, "test-key".toCharArray())
            assertEquals("model-a", models?.single()?.id)
            val provider = KoogTranslationProvider(TranslationSecretStore { "test-key".toCharArray() }, InMemoryProtocolCapabilityCache())
            val result = provider.translate(TranslationRequest(account, "hello", "en", "zh", 32, TranslationSource("github", "repository", TranslationVisibility.PUBLIC)))
            assertEquals("译文", result.text)
            assertTrue(paths.containsAll(listOf("/v1/models", "/v1/chat/completions")))
            assertEquals(listOf("Bearer test-key", "Bearer test-key"), authorizations.toList())
        } finally {
            server.stop(0)
        }
    }
}
