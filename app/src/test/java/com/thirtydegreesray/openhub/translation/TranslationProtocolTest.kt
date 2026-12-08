package com.thirtydegreesray.openhub.translation

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference

class TranslationProtocolTest {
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
                id = "account", providerId = "custom", serviceRegionId = "local",
                baseUrl = "http://127.0.0.1:${server.address.port}", modelName = "model-a",
                protocol = TranslationProtocol.ANTHROPIC_MESSAGES, secretRef = "secret",
                configVersion = 1, allowLocalHttp = true,
            )
            val provider = KoogTranslationProvider(TranslationSecretStore { "anthropic-test-key".toCharArray() }, InMemoryProtocolCapabilityCache())
            assertEquals("译文", provider.translate(TranslationRequest(account, "hello", "en", "zh", 32)).text)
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
                id = "account", providerId = "custom", serviceRegionId = "local",
                baseUrl = "http://127.0.0.1:${server.address.port}/v1", modelName = "model-a",
                protocol = TranslationProtocol.OPENAI_CHAT_COMPLETIONS, secretRef = "secret",
                configVersion = 1, allowLocalHttp = true,
            )
            val models = KoogOpenAiModelDiscovery().discover(account, "test-key".toCharArray())
            assertEquals("model-a", models?.single()?.id)
            val provider = KoogTranslationProvider(TranslationSecretStore { "test-key".toCharArray() }, InMemoryProtocolCapabilityCache())
            val result = provider.translate(TranslationRequest(account, "hello", "en", "zh", 32))
            assertEquals("译文", result.text)
            assertTrue(paths.containsAll(listOf("/v1/models", "/v1/chat/completions")))
            assertEquals(listOf("Bearer test-key", "Bearer test-key"), authorizations.toList())
        } finally {
            server.stop(0)
        }
    }
}
