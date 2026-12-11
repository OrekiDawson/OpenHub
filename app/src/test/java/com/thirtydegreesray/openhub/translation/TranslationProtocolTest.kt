package com.thirtydegreesray.openhub.translation

import ai.koog.http.client.ktor.KtorKoogHttpClient
import com.sun.net.httpserver.HttpServer
import com.google.gson.JsonParser
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicInteger

class TranslationProtocolTest {
    @Test
    fun Together模型发现支持裸数组与兼容对象() = runBlocking {
        val paths = CopyOnWriteArrayList<String>()
        val authorizations = CopyOnWriteArrayList<String>()
        val responseIndex = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            paths.add("${exchange.requestMethod} ${exchange.requestURI}")
            authorizations.add(exchange.requestHeaders.getFirst("Authorization").orEmpty())
            val json = when (responseIndex.getAndIncrement()) {
                0 -> """[{"id":"org/model-b"},{"id":"org/model-a"},{"id":"org/model-a","type":"chat"},{"id":"org/vector","type":"embedding"},{"id":"org/image","type":"image"},{"id":5}]"""
                1 -> """{"data":[{"id":"org/model-c"}]}"""
                2 -> """[{"id":5},{"display_name":"无模型标识"}]"""
                else -> """[]"""
            }
            val response = json.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        server.start()
        try {
            val account = TranslationAccount(
                "account", "github", "together", "custom-endpoint", "http://127.0.0.1:${server.address.port}/gateway/v1",
                "org/model-a", TranslationProtocol.OPENAI_CHAT_COMPLETIONS, "secret", 1, allowLocalHttp = true,
            )
            val discovery = KoogModelDiscovery()
            val key = "test-key".toCharArray()
            val first = requireNotNull(discovery.discover(account, key))
            assertEquals(listOf("org/model-a", "org/model-b"), first.map { it.id })
            assertEquals(listOf(true, null), first.map { it.supportsTextTranslation })
            assertTrue(first.all { it.providerId == "together" && it.serviceRegionId == "custom-endpoint" })
            assertTrue(key.all { it == '\u0000' })
            val catalog = CachedTranslationModelCatalog(
                TranslationSecretStore { "test-key".toCharArray() }, discovery,
                metadataSource = TranslationModelMetadataSource { _, _ -> emptyMap() },
            )
            assertEquals("org/model-c", catalog.getModels(account).models.single().id)
            val stale = catalog.getModels(account, forceRefresh = true)
            assertTrue(stale.isStale)
            assertEquals("org/model-c", stale.models.single().id)
            val empty = catalog.getModels(account, forceRefresh = true)
            assertTrue(empty.models.isEmpty() && !empty.isStale)
            assertEquals(List(4) { "GET /gateway/v1/models" }, paths.toList())
            assertEquals(List(4) { "Bearer test-key" }, authorizations.toList())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun Gemini模型发现翻页且翻译使用原生路径和请求头() = runBlocking {
        val calls = CopyOnWriteArrayList<String>()
        val sentTranslation = AtomicReference<String>()
        val generated = AtomicInteger()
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
                val finishReason = if (generated.getAndIncrement() == 0) "MAX_TOKENS" else "STOP"
                """{"candidates":[{"finishReason":"$finishReason","content":{"parts":[{"text":"thinking","thought":true},{"text":"译文"}]}}],"usageMetadata":{"promptTokenCount":14,"candidatesTokenCount":4}}"""
            }
            val body = json.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val account = TranslationAccount("account", "github", "google-gemini", "local",
                "http://127.0.0.1:${server.address.port}/gateway/models", "models/gemini-a",
                TranslationProtocol.GEMINI_NATIVE, "secret", 1, allowLocalHttp = true,
                limits = TranslationLimits(maxOutputTokens = 64))
            val models = requireNotNull(KoogModelDiscovery().discover(account, "secret-test".toCharArray()))
            assertEquals(listOf("embed-a", "gemini-a"), models.map { it.id })
            assertEquals(listOf(false, null), models.map { it.supportsTextTranslation })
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
            val repository = TranslationRepository(provider, BoundedTranslationCache())
            assertThrows(TranslationOutputLimitException::class.java) {
                runBlocking { repository.translate(request) }
            }
            val result = repository.translate(request)
            assertEquals(result, repository.translate(request))
            assertEquals("译文", result.text)
            assertEquals(14L, result.inputTokens)
            assertEquals(4L, result.outputTokens)
            assertEquals(TranslationProtocol.GEMINI_NATIVE, result.protocol)
            val body = JsonParser.parseString(sentTranslation.get()).asJsonObject
            assertEquals(64, body.getAsJsonObject("generationConfig").get("maxOutputTokens").asInt)
            assertTrue(body.has("systemInstruction"))
            assertTrue(body.get("contents").toString().contains("Translate me"))
            assertTrue(!body.has("tools") && !body.has("toolConfig"))
            assertEquals(listOf("GET /gateway/models secret-test", "GET /gateway/models secret-test",
                "POST /gateway/models/gemini-a:generateContent secret-test",
                "POST /gateway/models/gemini-a:generateContent secret-test"), calls.toList())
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
    fun `anthropic messages use configured endpoint and do not cache truncated output`() = runBlocking {
        val path = AtomicReference<String>()
        val key = AtomicReference<String>()
        val tokens = AtomicInteger()
        val requests = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            path.set(exchange.requestURI.path)
            key.set(exchange.requestHeaders.getFirst("x-api-key"))
            tokens.set(exchange.requestBody.reader().use {
                JsonParser.parseReader(it).asJsonObject.get("max_tokens").asInt
            })
            val stopReason = if (requests.getAndIncrement() == 0) "max_tokens" else "end_turn"
            val body = """{"id":"msg-test","type":"message","role":"assistant","content":[{"type":"text","text":"译文"}],"model":"model-a","stop_reason":"$stopReason","usage":{"input_tokens":1,"output_tokens":1}}""".toByteArray(Charsets.UTF_8)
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
                limits = TranslationLimits(maxOutputTokens = 2048),
            )
            val provider = KoogTranslationProvider(TranslationSecretStore { "anthropic-test-key".toCharArray() }, InMemoryProtocolCapabilityCache())
            val request = TranslationRequest(account, "hello", "en", "zh", 32,
                TranslationSource("github", "repository", TranslationVisibility.PUBLIC))
            val repository = TranslationRepository(provider, BoundedTranslationCache())
            org.junit.Assert.assertThrows(TranslationOutputLimitException::class.java) {
                runBlocking { repository.translate(request) }
            }
            val complete = repository.translate(request)
            assertEquals("译文", complete.text)
            assertEquals(1L, complete.inputTokens)
            assertEquals(1L, complete.outputTokens)
            assertEquals(complete, repository.translate(request))
            assertEquals(2, requests.get())
            assertEquals("/v1/messages", path.get())
            assertEquals("anthropic-test-key", key.get())
            assertEquals(2048, tokens.get())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun 请求配额按账号隔离且取消释放等待位置() = runBlocking {
        withTimeout(5_000) {
            val account = TranslationAccount("limits", "owner", "custom", "default", "https://example.org/v1",
                "model", TranslationProtocol.OPENAI_RESPONSES, "ref", 1, limits = TranslationLimits(concurrency = 1))
            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val first = async {
                CloudTranslationLimits.run(account) {
                    entered.complete(Unit)
                    release.await()
                    "first"
                }
            }
            entered.await()
            val queued = async { CloudTranslationLimits.run(account) { "queued" } }
            yield()
            assertTrue(!queued.isCompleted)
            assertEquals("other", CloudTranslationLimits.run(account.copy(id = "other")) { "other" })
            queued.cancelAndJoin()
            release.complete(Unit)
            assertEquals("first", first.await())
            assertEquals("next", CloudTranslationLimits.run(account) { "next" })
        }
    }

    @Test
    fun 保存新并发值后保留旧请求占用的名额() = runBlocking {
        withTimeout(5_000) {
            val account = TranslationAccount("limits-changed", "owner", "custom", "default", "https://example.org/v1",
                "model", TranslationProtocol.OPENAI_RESPONSES, "ref", 1, limits = TranslationLimits(concurrency = 2))
            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val first = async {
                CloudTranslationLimits.run(account) {
                    entered.complete(Unit)
                    release.await()
                    "first"
                }
            }
            entered.await()
            val changed = account.copy(configVersion = 2, limits = TranslationLimits(concurrency = 1))
            val queued = async { CloudTranslationLimits.run(changed) { "queued" } }
            yield()
            assertTrue(!queued.isCompleted)
            val stale = async { CloudTranslationLimits.run(account) { "stale" } }
            yield()
            assertTrue(!stale.isCompleted)
            stale.cancelAndJoin()
            release.complete(Unit)
            assertEquals("first", first.await())
            assertEquals("queued", queued.await())
        }
    }

    @Test
    fun 释放名额时新请求不能越过先到的翻译() = runBlocking {
        withTimeout(5_000) {
            val account = TranslationAccount("fifo", "owner", "custom", "default", "https://example.org/v1",
                "model", TranslationProtocol.OPENAI_RESPONSES, "ref", 1, limits = TranslationLimits(concurrency = 1))
            val owned = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val order = mutableListOf<String>()
            val scope = this
            val first = async {
                CloudTranslationLimits.run(account) {
                    owned.complete(Unit)
                    release.await()
                }
                // 在等待者恢复运行前发起新请求。
                scope.async(start = CoroutineStart.UNDISPATCHED) {
                    CloudTranslationLimits.run(account) { order.add("late") }
                }
            }
            owned.await()
            val waiting = async(start = CoroutineStart.UNDISPATCHED) {
                CloudTranslationLimits.run(account) { order.add("waiting") }
            }
            release.complete(Unit)
            waiting.await()
            first.await().await()
            assertEquals(listOf("waiting", "late"), order)
        }
    }

    @Test
    fun 超时报告专用错误且释放账号配额() {
        val account = TranslationAccount("timeout", "owner", "custom", "default", "https://example.org/v1",
            "model", TranslationProtocol.OPENAI_RESPONSES, "ref", 1,
            limits = TranslationLimits(timeoutSeconds = 5, concurrency = 1))
        org.junit.Assert.assertThrows(TranslationTimeoutException::class.java) {
            runBlocking { CloudTranslationLimits.run(account) { delay(7_000) } }
        }
        assertEquals("next", runBlocking { CloudTranslationLimits.run(account) { "next" } })
    }

    @Test
    fun `openai chat and model discovery use configured endpoint`() = runBlocking {
        verifyOpenAiChatAndDiscovery("custom", "local", "/v1", "model-a",
            TranslationProtocol.OPENAI_CHAT_COMPLETIONS)
    }

    @Test
    fun Fireworks预设保留推理地址前缀和完整模型标识() = runBlocking {
        val region = requireNotNull(TranslationProviderRegistry.find("fireworks"))
            .regions.single { it.id == "global" }
        val path = java.net.URI.create(region.baseUrl).path
        assertEquals("/inference/v1", path)
        verifyOpenAiChatAndDiscovery("fireworks", region.id, path, "accounts/test/models/model-a",
            requireNotNull(region.defaultProtocol))
    }

    @Test
    fun DeepInfra预设保留版本在协议名称之前的路径() = runBlocking {
        val region = requireNotNull(TranslationProviderRegistry.find("deepinfra"))
            .regions.single { it.id == "global" }
        val path = java.net.URI.create(region.baseUrl).path
        assertEquals("/v1/openai", path)
        assertEquals("v1/openai/chat/completions",
            OpenAiEndpointAddress.parse(region.baseUrl + "/chat/completions").chatCompletionsPath)
        assertEquals("v1/openai/models",
            OpenAiEndpointAddress.parse(region.baseUrl + "/responses").modelsPath)
        assertEquals("v1/openai/models",
            OpenAiEndpointAddress.parse("https://API.DEEPINFRA.COM.:443/v1/openai").modelsPath)
        verifyOpenAiChatAndDiscovery("deepinfra", region.id, path, "org/model-a",
            requireNotNull(region.defaultProtocol), configuredBaseUrl = region.baseUrl)
    }

    @Test
    fun SambaCloud模型列表接受公开响应的字段组合() = runBlocking {
        val region = requireNotNull(TranslationProviderRegistry.find("sambanova")).regions.single { it.id == "global" }
        verifyOpenAiChatAndDiscovery(
            "sambanova", region.id, "/v1", "fixture-model", requireNotNull(region.defaultProtocol),
            configuredBaseUrl = region.baseUrl,
            modelsResponse = """{"object":"list","data":[{"id":"fixture-model","object":"model","owned_by":"test","context_length":4096,"max_completion_tokens":512,"pricing":{"prompt":"0.01"},"sn_metadata":{}}]}""",
            expectedContextLength = 4096,
        )
    }

    @Test
    fun 其他网关的版本与协议路径继续补全默认版本() {
        assertEquals("gateway/v2/openai/v1/models",
            OpenAiEndpointAddress.parse("https://gateway.example/gateway/v2/openai").modelsPath)
        assertEquals("v1/openai/v1/chat/completions",
            OpenAiEndpointAddress.parse("https://api.deepinfra.com:8443/v1/openai").chatCompletionsPath)
    }

    private suspend fun verifyOpenAiChatAndDiscovery(
        providerId: String,
        regionId: String,
        basePath: String,
        modelId: String,
        protocol: TranslationProtocol,
        configuredBaseUrl: String? = null,
        modelsResponse: String = """{"object":"list","data":[{"id":"$modelId","object":"model","created":0,"owned_by":"test"}]}""",
        expectedContextLength: Long? = null,
    ) {
        val paths = CopyOnWriteArrayList<String>()
        val authorizations = CopyOnWriteArrayList<String>()
        val translatedModel = AtomicReference<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            paths.add("${exchange.requestMethod} ${exchange.requestURI}")
            authorizations.add(exchange.requestHeaders.getFirst("Authorization").orEmpty())
            val response = when (exchange.requestURI.path) {
                "$basePath/models" -> modelsResponse
                "$basePath/chat/completions" -> {
                    val request = exchange.requestBody.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    translatedModel.set(JsonParser.parseString(request).asJsonObject["model"].asString)
                    """{"id":"test","object":"chat.completion","created":0,"model":"$modelId","choices":[{"index":0,"message":{"role":"assistant","content":"译文"},"finish_reason":"stop"}]}"""
                }
                else -> "{}"
            }.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
        val testClient = configuredBaseUrl?.let { address ->
            val expectedHost = java.net.URI.create(address).host
            HttpClient(OkHttp) {
                engine {
                    addInterceptor { chain ->
                        val request = chain.request()
                        check(request.url.host == expectedHost && request.url.isHttps)
                        val localUrl = request.url.newBuilder()
                            .scheme("http").host("127.0.0.1").port(server.address.port).build()
                        chain.proceed(request.newBuilder().url(localUrl).build())
                    }
                }
            }
        }
        val factory = testClient?.let { KtorKoogHttpClient.Factory(baseClient = it) }
            ?: TranslationHttpClient.factory
        try {
            server.start()
            val account = TranslationAccount(
                id = "account", githubAccountId = "github", providerId = providerId, serviceRegionId = regionId,
                baseUrl = configuredBaseUrl ?: "http://127.0.0.1:${server.address.port}$basePath", modelName = modelId,
                protocol = protocol, secretRef = "secret",
                configVersion = 1, allowLocalHttp = configuredBaseUrl == null,
            )
            val models = KoogModelDiscovery(factory).discover(account, "test-key".toCharArray())
            assertEquals(modelId, models?.single()?.id)
            assertEquals(providerId, models?.single()?.providerId)
            assertEquals(regionId, models?.single()?.serviceRegionId)
            assertEquals(expectedContextLength, models?.single()?.contextLength)
            assertEquals(null, models?.single()?.referenceInputPrice)
            val provider = KoogTranslationProvider(TranslationSecretStore { "test-key".toCharArray() },
                InMemoryProtocolCapabilityCache(), factory)
            val result = provider.translate(TranslationRequest(account, "hello", "en", "zh", 32, TranslationSource("github", "repository", TranslationVisibility.PUBLIC)))
            assertEquals("译文", result.text)
            assertEquals(modelId, translatedModel.get())
            assertEquals(listOf("GET $basePath/models", "POST $basePath/chat/completions"), paths.toList())
            assertEquals(listOf("Bearer test-key", "Bearer test-key"), authorizations.toList())
        } finally {
            testClient?.close()
            server.stop(0)
        }
    }
}
