package com.thirtydegreesray.openhub.translation

import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.yield
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.CoroutineContext

class TranslationCatalogTest {
    @Test
    fun 目录仅补充已发现模型并跳过无关字段() = runBlocking {
        val json = """{"openai":{"name":"OpenAI","models":{"gpt":{"name":"GPT","modalities":{"input":["text"]},"limit":{"context":512},"cost":{"input":0.5}},"bad":null,"other":{"name":"Other"}}},"obsolete":null}"""
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(json.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val source = ModelsDevModelMetadataSource(client)
        assertEquals(
            mapOf("gpt" to TranslationModelMetadata("GPT", true, 512, 0.5)),
            source.getMetadata("openai", setOf("gpt", "bad", "missing")),
        )
    }

    @Test
    fun `private content requires authorization for the current account and endpoint`() = runBlocking {
        var calls = 0
        val provider = object : TranslationProvider {
            override suspend fun translate(request: TranslationRequest): TranslationResult {
                calls++
                return TranslationResult("译文", request.account.providerId, request.account.modelName, request.account.protocol)
            }
        }
        val repository = TranslationRepository(provider, BoundedTranslationCache())
        val account = account().copy(githubAccountId = "github-a")
        val source = TranslationSource("github-a", "owner/repo", TranslationVisibility.PRIVATE)
        val request = TranslationRequest(account, "secret", "en", "zh", 32, source)
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.translate(request) } }
        var secretReads = 0
        val cloudProvider = KoogTranslationProvider(TranslationSecretStore {
            secretReads++
            "key".toCharArray()
        }, InMemoryProtocolCapabilityCache())
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) { runBlocking { cloudProvider.translate(request) } }
        assertEquals(0, secretReads)
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.translate(request.copy(source = source.copy(visibility = TranslationVisibility.UNKNOWN))) }
        }
        val consent = PrivateContentConsent(source.githubAccountId, account.id, account.providerId,
            account.serviceRegionId, account.baseUrl, account.configVersion)
        val authorized = request.copy(privateContentConsent = consent)
        assertEquals("译文", repository.translate(authorized).text)
        assertEquals("译文", repository.translate(authorized).text)
        assertEquals(1, calls)
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.translate(request, forceRefresh = true) }
        }
        assertEquals("译文", repository.translate(authorized, forceRefresh = true).text)
        assertEquals("译文", repository.translate(authorized).text)
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.translate(authorized.copy(source = source.copy(githubAccountId = "github-b"))) }
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.translate(authorized.copy(account = account.copy(baseUrl = "https://other.example/v1"))) }
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.translate(request) } }
        assertEquals(2, calls)
    }

    @Test
    fun `public translation cache separates GitHub accounts and content scopes`() = runBlocking {
        var calls = 0
        val provider = object : TranslationProvider {
            override suspend fun translate(request: TranslationRequest): TranslationResult {
                calls++
                return TranslationResult("译文$calls", request.account.providerId, request.account.modelName, request.account.protocol)
            }
        }
        val repository = TranslationRepository(provider, BoundedTranslationCache())
        val source = TranslationSource("github-a", "owner/repo-a", TranslationVisibility.PUBLIC)
        val request = TranslationRequest(account().copy(githubAccountId = "github-a"), "hello", "en", "zh", 32, source)
        assertEquals("译文1", repository.translate(request).text)
        assertEquals("译文2", repository.translate(request.copy(account = request.account.copy(githubAccountId = "github-b"), source = source.copy(githubAccountId = "github-b"))).text)
        assertEquals("译文3", repository.translate(request.copy(source = source.copy(contentScope = "owner/repo-b"))).text)
    }

    @Test
    fun 云翻译仅统计新请求且未知用量不会计为零() = runBlocking {
        val account = account()
        val request = TranslationRequest(account, "text", "en", "zh", 64,
            TranslationSource(account.githubAccountId, "repository", TranslationVisibility.PUBLIC))
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var calls = 0
        val repository = TranslationRepository(TranslationProvider {
            if (++calls == 1) {
                started.complete(Unit)
                release.await()
            }
            TranslationResult("译文", account.providerId, account.modelName, account.protocol,
                inputTokens = 13, outputTokens = if (calls == 1) 5 else null)
        }, BoundedTranslationCache())
        val direct = TranslationUsage()
        val reused = TranslationUsage()
        val first = async(direct) { repository.translate(request) }
        checkNotNull(withTimeoutOrNull(5_000) { started.await() })
        val shared = async(reused) { repository.translate(request) }
        yield()
        release.complete(Unit)
        assertEquals(first.await(), shared.await())
        withContext(reused) { repository.translate(request) }
        assertTrue(direct.hasNewRequest)
        assertFalse(reused.hasNewRequest)
        assertEquals(13L, direct.inputTokens)
        assertEquals(5L, direct.outputTokens)
        withContext(direct) { repository.translate(request.copy(text = "another")) }
        assertEquals(26L, direct.inputTokens)
        assertEquals(null, direct.outputTokens)
        assertEquals(2, calls)
    }

    @Test
    fun 并发重译共享实际请求而非旧缓存() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var calls = 0
        val provider = TranslationProvider { request ->
            calls++
            if (calls == 2) {
                started.complete(Unit)
                release.await()
            }
            TranslationResult("译文$calls", request.account.providerId, request.account.modelName, request.account.protocol)
        }
        val repository = TranslationRepository(provider, BoundedTranslationCache())
        val account = account()
        val source = TranslationSource(account.githubAccountId, "repository", TranslationVisibility.PUBLIC)
        val request = TranslationRequest(account, "hello", "en", "zh", 32, source)
        assertEquals("译文1", repository.translate(request).text)
        val first = async { repository.translate(request, forceRefresh = true).text }
        checkNotNull(withTimeoutOrNull(5_000) { started.await() }) { "重译未触发第二次实际请求" }
        val second = async { repository.translate(request, forceRefresh = true).text }
        yield()
        release.complete(Unit)
        assertEquals("译文2", first.await())
        assertEquals("译文2", second.await())
        assertEquals("译文2", repository.translate(request).text)
        assertEquals(2, calls)
    }

    @Test
    fun `concurrent failed refresh preserves stale warning for every caller`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var calls = 0
        val discovery = object : TranslationModelDiscovery {
            override suspend fun discover(account: TranslationAccount, apiKey: CharArray): List<TranslationModelOption>? {
                calls++
                if (calls == 1) return listOf(TranslationModelOption("model", account.providerId, account.serviceRegionId))
                started.complete(Unit)
                release.await()
                error("模拟刷新失败")
            }
        }
        val catalog = CachedTranslationModelCatalog(
            TranslationSecretStore { "key".toCharArray() }, discovery, metadataSource = noModelMetadata,
        )
        val account = account()
        catalog.getModels(account)
        val first = async { catalog.getModels(account, forceRefresh = true) }
        started.await()
        val second = async { catalog.getModels(account, forceRefresh = true) }
        yield()
        release.complete(Unit)
        val results = listOf(first.await(), second.await())
        assertEquals(2, calls)
        assertTrue(results.all { it.isStale && !it.warning.isNullOrBlank() })
    }

    @Test
    fun `translation cache separates endpoint and protocol`() = runBlocking {
        var calls = 0
        val provider = object : TranslationProvider {
            override suspend fun translate(request: TranslationRequest): TranslationResult {
                calls++
                return TranslationResult("译文$calls", request.account.providerId, request.account.modelName, request.account.protocol)
            }
        }
        val repository = TranslationRepository(provider, BoundedTranslationCache())
        val original = account()
        val request = TranslationRequest(original, "hello", "en", "zh", 32, TranslationSource("github", "repository", TranslationVisibility.PUBLIC))
        assertEquals("译文1", repository.translate(request).text)
        assertEquals("译文1", repository.translate(request).text)
        assertEquals("译文2", repository.translate(request.copy(account = original.copy(baseUrl = "https://other.example/v1"))).text)
        assertEquals("译文3", repository.translate(request.copy(account = original.copy(protocol = TranslationProtocol.OPENAI_RESPONSES))).text)
        assertEquals("译文4", repository.translate(request.copy(maxOutputTokens = 64)).text)
    }

    @Test
    fun `revoking local HTTP blocks cached translation and model results`() = runBlocking {
        val allowed = account().copy(baseUrl = "http://127.0.0.1:8080/v1", allowLocalHttp = true)
        val denied = allowed.copy(allowLocalHttp = false)
        val provider = object : TranslationProvider {
            override suspend fun translate(request: TranslationRequest) = TranslationResult(
                "译文", request.account.providerId, request.account.modelName, request.account.protocol,
            )
        }
        val repository = TranslationRepository(provider, BoundedTranslationCache())
        val request = TranslationRequest(allowed, "hello", "en", "zh", 32, TranslationSource("github", "repository", TranslationVisibility.PUBLIC))
        assertEquals("译文", repository.translate(request).text)
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.translate(request.copy(account = denied)) }
        }

        val catalog = CachedTranslationModelCatalog(
            TranslationSecretStore { "key".toCharArray() }, FakeDiscovery(), metadataSource = noModelMetadata,
        )
        catalog.getModels(allowed)
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            runBlocking { catalog.getModels(denied) }
        }
        Unit
    }

    @Test
    fun `local HTTP requires explicit consent and remote HTTP stays prohibited`() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            OpenAiEndpointAddress.parse("http://127.0.0.1:8080/v1")
        }
        assertEquals("http://127.0.0.1:8080", OpenAiEndpointAddress.parse("http://127.0.0.1:8080/v1", true).origin)
        assertEquals("http://[::1]:8080", OpenAiEndpointAddress.parse("http://[::1]:8080/v1", true).origin)
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            OpenAiEndpointAddress.parse("http://example.com/v1", true)
        }
        assertEquals("https://example.com", OpenAiEndpointAddress.parse("https://example.com/v1").origin)
    }

    @Test
    fun `catalog includes required vendor identities without duplicate ids`() {
        val ids = TranslationProviderRegistry.providers.map(TranslationProviderPreset::id)
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.size >= 71)
        listOf(
            "deepseek", "qwen-bailian", "zhipu-glm", "moonshot-kimi", "minimax-cn",
            "volcengine-byteplus", "baidu-qianfan", "tencent-tokenhub", "hunyuan", "stepfun", "xiaomi-mimo",
            "meituan-longcat", "baichuan", "01ai", "iflytek-spark", "sense-nova",
            "openai", "anthropic", "google-gemini", "xai", "mistral", "cohere", "perplexity", "ai21",
            "azure-foundry", "vertex-ai", "amazon-bedrock", "github-models", "nvidia-nim",
            "cloudflare-workers-ai", "huggingface", "groq", "cerebras", "together", "fireworks",
            "deepinfra", "sambanova", "nebius", "novita", "replicate", "huaweicloud-modelarts",
            "modelscope", "ppio", "qiniu-maas", "ctyun-xirang", "lanyun-maas", "openrouter",
            "siliconflow", "aihubmix", "dmxapi", "302ai", "pixmind", "vercel-ai-gateway", "poe",
            "cherryin", "burncloud", "aionly", "ocoolai", "ikun-code", "maoli-api", "kkai",
            "rabbit-api", "new-api", "one-api", "litellm", "ollama", "lm-studio", "vllm", "sglang",
            "llama-cpp", "localai", "gpustack",
        ).forEach { assertTrue("缺少预设 $it", it in ids) }
    }

    @Test
    fun KimiArena预设与共享目录和协议路径一致() {
        val file = sequenceOf(File("docs"), File("../docs"))
            .map { File(it, "provider-catalog/kimiarena.json") }.first { it.isFile }
        val metadata = JsonParser.parseString(file.readText()).asJsonObject
        val preset = requireNotNull(TranslationProviderRegistry.find(metadata["id"].asString))
        val region = preset.regions.single()
        assertEquals(metadata["displayName"].asString, preset.brandName)
        assertEquals(metadata["website"].asString, preset.officialWebsite)
        assertEquals(metadata["usagePage"].asString, preset.billingUrl)
        assertEquals(metadata["guide"].asString, region.documentationUrl)
        assertEquals(metadata["publicSettings"].asString, region.sourceUrl)
        assertEquals(metadata["apiBaseUrl"].asString, region.baseUrl)
        assertEquals(TranslationProviderCategory.AGGREGATOR, preset.category)
        assertEquals(TranslationAuthentication.BEARER_API_KEY, region.authentication)
        val protocol = TranslationProtocol.valueOf(metadata["openHubDefaultProtocol"].asString)
        assertEquals(protocol, region.defaultProtocol)
        val supported = metadata["supportedOpenHubProtocols"].asJsonArray
            .map { TranslationProtocol.valueOf(it.asString) }.toSet()
        assertEquals(supported, region.protocols)
        assertTrue(protocol in supported)
        assertEquals(TranslationValidationState.NOT_RUN, region.validationState)
        assertTrue(preset.id != requireNotNull(TranslationProviderRegistry.find("moonshot-kimi")).id)
        val address = OpenAiEndpointAddress.parse(region.baseUrl)
        assertEquals("https://kimiarena.com", address.origin)
        assertEquals("v1/responses", address.responsesPath)
        assertEquals("v1/models", address.modelsPath)
    }

    @Test
    fun 官方Gemini预设与共享记录一致且不为KimiArena推断协议() {
        val file = sequenceOf(File("docs"), File("../docs"))
            .map { File(it, "provider-catalog/google-gemini.json") }.first { it.isFile }
        val metadata = JsonParser.parseString(file.readText()).asJsonObject
        val preset = requireNotNull(TranslationProviderRegistry.find(metadata["id"].asString))
        val region = preset.regions.single()
        assertEquals(metadata["displayName"].asString, preset.brandName)
        assertEquals(metadata["website"].asString, preset.officialWebsite)
        assertEquals(metadata["apiBaseUrl"].asString, region.baseUrl)
        assertEquals(TranslationAuthentication.valueOf(metadata["authentication"].asString.uppercase()), region.authentication)
        val protocol = TranslationProtocol.valueOf(metadata["openHubDefaultProtocol"].asString)
        assertEquals(protocol, region.defaultProtocol)
        assertEquals(metadata["supportedOpenHubProtocols"].asJsonArray.map { TranslationProtocol.valueOf(it.asString) }.toSet(),
            region.protocols)
        assertEquals(TranslationValidationState.NOT_RUN, region.validationState)
        assertFalse(requireNotNull(TranslationProviderRegistry.find("kimiarena")).regions.any { protocol in it.protocols })
    }

    @Test
    fun 计费用量入口匹配已选择的地区() {
        val siliconflow = requireNotNull(TranslationProviderRegistry.find("siliconflow"))
        val mainland = siliconflow.regions.single { it.id == "mainland" }
        val international = siliconflow.regions.single { it.id == "international" }
        assertEquals("https://cloud.siliconflow.cn/account/expense", siliconflow.billingPage(mainland))
        assertEquals(null, siliconflow.billingPage(international))
        assertEquals("https://cloud.siliconflow.com/", international.apiConsoleUrl)
        for (id in listOf("zhipu-glm", "minimax-cn")) {
            val provider = requireNotNull(TranslationProviderRegistry.find(id))
            assertTrue(provider.billingPage(provider.regions.single { it.id == "mainland" }) != null)
            assertEquals(null, provider.billingPage(provider.regions.single { it.id == "international" }))
        }
        val bailian = requireNotNull(TranslationProviderRegistry.find("qwen-bailian"))
        assertEquals(6, bailian.regions.size)
        bailian.regions.forEach { region ->
            assertEquals("https://bailian.console.aliyun.com/", bailian.billingPage(region))
        }
        val relay = requireNotNull(TranslationProviderRegistry.find("kimiarena"))
        assertEquals("https://kimiarena.com/key-usage", relay.billingPage(relay.regions.single()))
    }

    @Test
    fun 推理预设沿用已有标识并匹配共享协议记录() {
        for (id in listOf("xai", "groq", "cerebras", "together", "fireworks", "deepinfra", "sambanova")) {
            val file = sequenceOf(File("docs"), File("../docs"))
                .map { File(it, "provider-catalog/$id.json") }.first { it.isFile }
            val record = JsonParser.parseString(file.readText()).asJsonObject
            val preset = requireNotNull(TranslationProviderRegistry.find(id))
            assertEquals(record["id"].asString, preset.id)
            assertEquals(record["displayName"].asString, preset.brandName)
            assertEquals(record["website"].asString, preset.officialWebsite)
            assertEquals(record["category"].asString, preset.category.name.lowercase())
            val region = preset.regions.first()
            assertEquals(record["region"].asString, region.id)
            assertEquals(record["apiBaseUrl"].asString, region.baseUrl)
            assertEquals(record["apiConsole"].asString, region.apiConsoleUrl)
            assertEquals(record["apiKeyPage"].asString, region.apiKeyUrl)
            assertEquals(record["guide"].asString, region.documentationUrl)
            assertEquals(record.get("usagePage")?.asString, preset.billingPage(region))
            assertEquals(record["authentication"].asString, region.authentication.name.lowercase())
            assertEquals(record["openHubDefaultProtocol"].asString, region.defaultProtocol?.name)
            assertEquals(record["supportedOpenHubProtocols"].asJsonArray.map { it.asString }.toSet(),
                region.protocols.map { it.name }.toSet())
            assertEquals(TranslationValidationState.NOT_RUN, region.validationState)
            val url = OpenAiEndpointAddress.parse(region.baseUrl)
            val evidence = record.getAsJsonObject("evidence")
            assertEquals("POST /" + url.chatCompletionsPath,
                evidence.getAsJsonObject("openai_chat_completions")["route"].asString)
            assertEquals("GET /" + url.modelsPath, evidence.getAsJsonObject("openai_models")["route"].asString)
            assertEquals("", preset.regions.single { it.id == "custom-endpoint" }.baseUrl)
        }
    }

    @Test
    fun `catalog separates cloud hosting and international accounts`() {
        val grouped = TranslationProviderRegistry.providers.groupingBy { it.category }.eachCount()
        assertEquals(22, grouped[TranslationProviderCategory.CLOUD_PLATFORM])
        assertTrue(grouped.getOrDefault(TranslationProviderCategory.AGGREGATOR, 0) >= 12)
        assertEquals(4, grouped[TranslationProviderCategory.THIRD_PARTY_RELAY])
        assertEquals(10, grouped[TranslationProviderCategory.SELF_HOSTED])

        for ((id, origin) in mapOf(
            "siliconflow" to "https://api.siliconflow.com",
            "minimax-cn" to "https://api.minimax.io",
        )) {
            val regions = requireNotNull(TranslationProviderRegistry.find(id)).regions
            val domestic = regions.single { it.id == "mainland" }
            val international = regions.single { it.id == "international" }
            val endpoint = OpenAiEndpointAddress.parse(international.baseUrl)
            assertEquals(origin, endpoint.origin)
            assertEquals("v1/chat/completions", endpoint.chatCompletionsPath)
            assertTrue(domestic.baseUrl != international.baseUrl)
            assertEquals(TranslationValidationState.NOT_RUN, international.validationState)
        }
    }

    @Test
    fun `models cache is isolated by region and retains successful entries after refresh failure`() = runBlocking {
        val clock = MutableTestClock(1_000L)
        val store = TranslationSecretStore { "test-key".toCharArray() }
        val discovery = FakeDiscovery()
        val catalog = CachedTranslationModelCatalog(store, discovery, clock, metadataSource = noModelMetadata)
        val beijing = account(region = "cn-beijing")
        val singapore = account(region = "ap-southeast-1")

        catalog.getModels(beijing)
        catalog.getModels(beijing)
        assertEquals(1, discovery.calls)
        catalog.getModels(singapore)
        assertEquals(2, discovery.calls)

        discovery.fail = true
        val stale = catalog.getModels(beijing, forceRefresh = true)
        assertTrue(stale.isStale)
        assertEquals(listOf("vendor-model-alias"), stale.models.map(TranslationModelOption::id))

        assertEquals(stale, catalog.getModels(beijing))
        assertFalse(catalog.getModels(singapore).isStale)
        assertEquals(3, discovery.calls)

        discovery.fail = false
        assertFalse(catalog.getModels(beijing, forceRefresh = true).isStale)
        assertFalse(catalog.getModels(beijing).isStale)
        assertEquals(4, discovery.calls)
    }

    @Test
    fun 发起页面关闭后其余页面共用一次接续刷新() = runBlocking {
        val firstStarted = CompletableDeferred<Unit>()
        val replacementStarted = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val nextStarted = CompletableDeferred<Unit>()
        val releaseNext = CompletableDeferred<Unit>()
        val credentials = mutableListOf<CharArray>()
        var calls = 0
        val discovery = object : TranslationModelDiscovery {
            override suspend fun discover(account: TranslationAccount, apiKey: CharArray): List<TranslationModelOption> {
                assertEquals("test-key", apiKey.concatToString())
                if (++calls == 1) {
                    firstStarted.complete(Unit)
                    awaitCancellation()
                }
                if (calls == 2) {
                    replacementStarted.complete(Unit)
                    release.await()
                } else {
                    nextStarted.complete(Unit)
                    releaseNext.await()
                }
                return listOf(TranslationModelOption("replacement", account.providerId, account.serviceRegionId))
            }
        }
        val catalog = CachedTranslationModelCatalog(
            TranslationSecretStore { "test-key".toCharArray().also(credentials::add) },
            discovery, metadataSource = noModelMetadata,
        )
        val account = account()
        val parked = ArrayDeque<Runnable>()
        var resumeLateWaiter = false
        val delayedDispatcher = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                if (resumeLateWaiter) block.run() else parked.addLast(block)
            }
        }
        withTimeout(5_000) {
            try {
                val first = async { catalog.getModels(account, forceRefresh = true) }
                firstStarted.await()
                val closedWaiter = async(start = CoroutineStart.UNDISPATCHED) { catalog.getModels(account, forceRefresh = true) }
                var configurationCurrent = true
                val outdatedWaiter = async(start = CoroutineStart.UNDISPATCHED) {
                    runCatching {
                        catalog.getModels(account, forceRefresh = true) { check(configurationCurrent) }
                    }
                }
                val lateWaiter = async(delayedDispatcher, start = CoroutineStart.UNDISPATCHED) {
                    catalog.getModels(account, forceRefresh = true)
                }
                val second = async(start = CoroutineStart.UNDISPATCHED) { catalog.getModels(account, forceRefresh = true) }
                closedWaiter.cancelAndJoin()
                assertEquals(1, calls)
                assertTrue(credentials.drop(2).all { key -> key.all { it == '\u0000' } })
                configurationCurrent = false
                first.cancelAndJoin()
                replacementStarted.await()
                release.complete(Unit)
                val result = second.await()
                assertEquals(listOf("replacement"), result.models.map { it.id })
                val next = async { catalog.getModels(account, forceRefresh = true) }
                nextStarted.await()
                resumeLateWaiter = true
                while (parked.isNotEmpty()) parked.removeFirst().run()
                assertEquals(result, lateWaiter.await())
                assertTrue(outdatedWaiter.await().exceptionOrNull() is IllegalStateException)
                assertEquals(result, catalog.getModels(account))
                assertEquals(3, calls)
                assertFalse(next.isCompleted)
                releaseNext.complete(Unit)
                assertEquals(result.models, next.await().models)
                assertTrue(credentials.all { key -> key.all { it == '\u0000' } })
            } finally {
                resumeLateWaiter = true
                while (parked.isNotEmpty()) parked.removeFirst().run()
            }
        }
    }

    @Test
    fun `manual model is accepted and unsupported discovery is explicit`() = runBlocking {
        val store = TranslationSecretStore { "test-key".toCharArray() }
        val discovery = FakeDiscovery()
        val catalog = CachedTranslationModelCatalog(store, discovery, metadataSource = noModelMetadata)
        val account = account(protocol = TranslationProtocol.ANTHROPIC_MESSAGES)
        val result = catalog.getModels(account)
        assertFalse(result.discoverySupported)
        assertTrue(result.warning.orEmpty().contains("手动"))
        assertEquals(0, discovery.calls)
        assertTrue(catalog.addManualModel(account, "my-private-alias").isManual)
    }

    private fun account(
        region: String = "cn-beijing",
        protocol: TranslationProtocol = TranslationProtocol.OPENAI_AUTO,
    ) = TranslationAccount(
        id = "account-$region",
        githubAccountId = "github",
        providerId = "test-provider",
        serviceRegionId = region,
        baseUrl = "https://api.example.test/v1",
        modelName = "vendor-model-alias",
        protocol = protocol,
        secretRef = "secret-$region",
        configVersion = 1,
    )

    private val noModelMetadata = TranslationModelMetadataSource { _, _ -> emptyMap() }

    private class FakeDiscovery : TranslationModelDiscovery {
        var calls = 0
        var fail = false

        override suspend fun discover(account: TranslationAccount, apiKey: CharArray): List<TranslationModelOption>? {
            calls += 1
            apiKey.fill('\u0000')
            check(!fail) { "模拟列表接口错误" }
            return listOf(TranslationModelOption("vendor-model-alias", account.providerId, account.serviceRegionId))
        }
    }

    private class MutableTestClock(initialMillis: Long) : Clock() {
        private val now = AtomicLong(initialMillis)
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = Instant.ofEpochMilli(now.get())
        override fun millis(): Long = now.get()
    }
}
