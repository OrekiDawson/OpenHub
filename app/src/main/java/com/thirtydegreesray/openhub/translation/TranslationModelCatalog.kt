package com.thirtydegreesray.openhub.translation

import ai.koog.http.client.KoogHttpClient
import ai.koog.prompt.executor.clients.openai.OpenAIClientSettings
import ai.koog.prompt.executor.clients.openai.OpenAILLMClient
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray as KotlinJsonArray
import kotlinx.serialization.json.JsonElement as KotlinJsonElement
import kotlinx.serialization.json.JsonObject as KotlinJsonObject
import kotlinx.serialization.json.JsonPrimitive as KotlinJsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.security.MessageDigest
import java.time.Clock
import java.util.concurrent.TimeUnit
import java.util.concurrent.ConcurrentHashMap

data class TranslationModelOption(
    val id: String,
    val providerId: String,
    val serviceRegionId: String,
    val displayName: String? = null,
    val supportsTextTranslation: Boolean? = null,
    val contextLength: Long? = null,
    val referenceInputPrice: Double? = null,
    val referenceOutputPrice: Double? = null,
    val referencePriceSource: String? = null,
    val isManual: Boolean = false,
)

data class TranslationModelCatalogResult(
    val models: List<TranslationModelOption>,
    val fetchedAtEpochMillis: Long?,
    val isStale: Boolean,
    val discoverySupported: Boolean,
    val warning: String? = null,
)

interface TranslationModelDiscovery {
    suspend fun discover(account: TranslationAccount, apiKey: CharArray): List<TranslationModelOption>?
}

data class TranslationModelMetadata(
    val displayName: String? = null,
    val supportsTextTranslation: Boolean? = null,
    val contextLength: Long? = null,
    val referenceInputPrice: Double? = null,
    val referenceOutputPrice: Double? = null,
)

fun interface TranslationModelMetadataSource {
    suspend fun getMetadata(providerId: String, modelIds: Set<String>): Map<String, TranslationModelMetadata>
}

/** Models.dev 只补充已有 API 模型的公开元数据，不增删账号 API 返回的模型，也不上传密钥。 */
class ModelsDevModelMetadataSource(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(15, TimeUnit.SECONDS)
        .build(),
    private val clock: Clock = Clock.systemUTC(),
) : TranslationModelMetadataSource {
    private val refreshMutex = Mutex()
    private data class Snapshot(
        val providers: Map<String, Map<String, TranslationModelMetadata>>,
        val fetchedAtMillis: Long,
    )

    @Volatile private var snapshot: Snapshot? = null

    override suspend fun getMetadata(providerId: String, modelIds: Set<String>): Map<String, TranslationModelMetadata> {
        if (modelIds.isEmpty()) return emptyMap()
        val catalog = currentSnapshot()
            ?: refreshMutex.withLock {
                currentSnapshot()
                    ?: Snapshot(fetchSnapshot(), clock.millis()).also { snapshot = it }
            }
        val models = catalog.providers[providerId] ?: return emptyMap()
        return modelIds.mapNotNull { id -> models[id]?.let { id to it } }.toMap()
    }

    private fun currentSnapshot(): Snapshot? =
        snapshot?.takeIf { clock.millis() - it.fetchedAtMillis < SNAPSHOT_TTL_MILLIS }

    private suspend fun fetchSnapshot(): Map<String, Map<String, TranslationModelMetadata>> = suspendCancellableCoroutine { continuation ->
        val request = Request.Builder().url("https://models.dev/api.json?type=all").get().build()
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWith(Result.failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val providers = response.use {
                        check(it.isSuccessful) { "Models.dev 元数据暂不可用" }
                        val body = it.body
                        if (body.source().request(MAX_CATALOG_BYTES + 1)) throw IOException("Models.dev 目录响应过大")
                        JsonReader(body.charStream()).use(::readProviders)
                    }
                    if (continuation.isActive) continuation.resumeWith(Result.success(providers))
                } catch (error: Exception) {
                    if (continuation.isActive) continuation.resumeWith(Result.failure(error))
                }
            }
        })
    }

    private fun readProviders(reader: JsonReader): Map<String, Map<String, TranslationModelMetadata>> = buildMap {
        reader.beginObject()
        while (reader.hasNext()) {
            val provider = reader.nextName()
            if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                reader.skipValue()
                continue
            }
            reader.beginObject()
            while (reader.hasNext()) {
                if (reader.nextName() == "models" && reader.peek() == JsonToken.BEGIN_OBJECT) {
                    put(provider, readModels(reader))
                } else {
                    reader.skipValue()
                }
            }
            reader.endObject()
        }
        reader.endObject()
        check(reader.peek() == JsonToken.END_DOCUMENT) { "Models.dev 目录格式无效" }
    }

    private fun readModels(reader: JsonReader): Map<String, TranslationModelMetadata> = buildMap {
        reader.beginObject()
        while (reader.hasNext()) {
            val id = reader.nextName()
            val item = JsonParser.parseReader(reader).takeIf(JsonElement::isJsonObject)?.asJsonObject ?: continue
            put(id, TranslationModelMetadata(
                displayName = item.stringValue("name"),
                supportsTextTranslation = item.objectValue("modalities")?.arrayValue("input")
                    ?.any { it.isJsonPrimitive && it.asString == "text" },
                contextLength = item.objectValue("limit")?.longValue("context"),
                referenceInputPrice = item.objectValue("cost")?.doubleValue("input"),
                referenceOutputPrice = item.objectValue("cost")?.doubleValue("output"),
            ))
        }
        reader.endObject()
    }

    private fun JsonObject.objectValue(key: String) = get(key)?.takeIf(JsonElement::isJsonObject)?.asJsonObject
    private fun JsonObject.arrayValue(key: String) = get(key)?.takeIf(JsonElement::isJsonArray)?.asJsonArray
    private fun JsonObject.stringValue(key: String) = get(key)?.takeIf(JsonElement::isJsonPrimitive)?.asString
    private fun JsonObject.longValue(key: String) = get(key)?.let { runCatching { it.asLong }.getOrNull() }
    private fun JsonObject.doubleValue(key: String) = get(key)?.let { runCatching { it.asDouble }.getOrNull() }

    companion object {
        private const val MAX_CATALOG_BYTES = 16L * 1024 * 1024
        const val SNAPSHOT_TTL_MILLIS = 24L * 60 * 60 * 1000
    }
}

/** 按配置选择供应商的模型列表接口，不发起推理或单模型探测。 */
class KoogModelDiscovery(
    private val httpClientFactory: KoogHttpClient.Factory = TranslationHttpClient.factory,
) : TranslationModelDiscovery {
    private val togetherNonTextTypes = setOf("image", "embedding", "moderation", "rerank", "audio", "transcribe", "video")

    override suspend fun discover(account: TranslationAccount, apiKey: CharArray): List<TranslationModelOption>? {
        if (account.protocol == TranslationProtocol.ANTHROPIC_MESSAGES) return null
        if (account.protocol == TranslationProtocol.GEMINI_NATIVE) {
            val client = GeminiTranslationClient(account, apiKey.concatToString(), httpClientFactory)
            apiKey.fill('\u0000')
            return client.discover()
        }
        val address = OpenAiEndpointAddress.parse(account.baseUrl, account.allowLocalHttp)
        val key = apiKey.concatToString()
        apiKey.fill('\u0000')
        if (account.providerId == "together") return discoverTogether(account, address, key)
        if (account.providerId == "sambanova") return discoverSambaNova(account, address, key)
        val client = OpenAILLMClient(
            apiKey = key,
            settings = OpenAIClientSettings(
                baseUrl = address.origin,
                chatCompletionsPath = address.chatCompletionsPath,
                responsesAPIPath = address.responsesPath,
                modelsPath = address.modelsPath,
            ),
            httpClientFactory = httpClientFactory,
        )
        try {
            return client.models().map { model ->
                TranslationModelOption(
                    id = model.id,
                    providerId = account.providerId,
                    serviceRegionId = account.serviceRegionId,
                )
            }.distinctBy(TranslationModelOption::id).sortedBy(TranslationModelOption::id)
        } finally {
            client.close()
        }
    }

    private suspend fun discoverTogether(
        account: TranslationAccount,
        address: OpenAiEndpointAddress,
        apiKey: String,
    ): List<TranslationModelOption> {
        val response = readCompatibleModelList(address, apiKey)
        val entries = response as? KotlinJsonArray ?: (response as? KotlinJsonObject)?.get("data") as? KotlinJsonArray
        requireNotNull(entries) { "Together AI 模型列表响应无效" }
        val identified = entries.filterIsInstance<KotlinJsonObject>().mapNotNull { model ->
            val id = (model["id"] as? KotlinJsonPrimitive)?.takeIf { it.isString }?.contentOrNull
                ?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val type = (model["type"] as? KotlinJsonPrimitive)?.contentOrNull
            id to type
        }
        require(entries.isEmpty() || identified.isNotEmpty()) { "Together AI 模型列表缺少有效标识" }
        return identified.filterNot { (_, type) -> type in togetherNonTextTypes }
            .groupBy({ it.first }, { it.second })
            .map { (id, types) ->
                TranslationModelOption(id, account.providerId, account.serviceRegionId,
                    supportsTextTranslation = true.takeIf { "chat" in types })
            }.sortedBy(TranslationModelOption::id)
    }

    private suspend fun discoverSambaNova(
        account: TranslationAccount,
        address: OpenAiEndpointAddress,
        apiKey: String,
    ): List<TranslationModelOption> {
        // 此目录不返回 Koog 的 OpenAI 模型类型所要求的 created 字段。
        val response = readCompatibleModelList(address, apiKey)
        val entries = (response as? KotlinJsonObject)?.get("data") as? KotlinJsonArray
        requireNotNull(entries) { "SambaCloud 模型列表响应无效" }
        val models = entries.filterIsInstance<KotlinJsonObject>().mapNotNull { model ->
            val id = (model["id"] as? KotlinJsonPrimitive)?.takeIf { it.isString }?.contentOrNull
                ?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val contextLength = (model["context_length"] as? KotlinJsonPrimitive)?.longOrNull?.takeIf { it > 0 }
            TranslationModelOption(id, account.providerId, account.serviceRegionId, contextLength = contextLength)
        }
        require(entries.isEmpty() || models.isNotEmpty()) { "SambaCloud 模型列表缺少有效标识" }
        return models.distinctBy(TranslationModelOption::id).sortedBy(TranslationModelOption::id)
    }

    private suspend fun readCompatibleModelList(address: OpenAiEndpointAddress, apiKey: String): KotlinJsonElement =
        httpClientFactory.create(
            clientName = "OpenAI-compatible model list",
            baseUrl = address.origin,
            headers = mapOf("Authorization" to "Bearer $apiKey"),
        ).use { it.get(address.modelsPath, KotlinJsonElement::class) }
}

interface TranslationModelCatalog {
    suspend fun getModels(
        account: TranslationAccount,
        forceRefresh: Boolean = false,
        checkCurrentAccount: suspend () -> Unit = {},
    ): TranslationModelCatalogResult
    suspend fun addManualModel(account: TranslationAccount, modelId: String): TranslationModelOption
}

/** 按账号、地域、端点、密钥指纹及配置版本缓存模型；失败刷新保留最后一次成功结果。 */
class CachedTranslationModelCatalog(
    private val secretStore: TranslationSecretStore,
    private val discovery: TranslationModelDiscovery,
    private val clock: Clock = Clock.systemUTC(),
    private val cacheTtlMillis: Long = DEFAULT_CACHE_TTL_MILLIS,
    private val metadataSource: TranslationModelMetadataSource = ModelsDevModelMetadataSource(),
) : TranslationModelCatalog {
    private data class Key(
        val accountId: String,
        val providerId: String,
        val serviceRegionId: String,
        val baseUrl: String,
        val protocol: TranslationProtocol,
        val credentialFingerprint: String,
        val configVersion: Long,
    )

    private data class Cached(val models: List<TranslationModelOption>, val fetchedAt: Long, val refreshFailed: Boolean = false)

    private sealed interface RefreshState {
        data object Waiting : RefreshState
        data object Running : RefreshState
        data class Completed(val result: Result<TranslationModelCatalogResult>) : RefreshState
    }

    private class Refresh {
        val state = MutableStateFlow<RefreshState>(RefreshState.Waiting)
        // 只在 pending 的原子更新中访问。
        var callers = 0
    }

    private val cache = ConcurrentHashMap<Key, Cached>()
    private val pending = ConcurrentHashMap<Key, Refresh>()

    override suspend fun getModels(
        account: TranslationAccount,
        forceRefresh: Boolean,
        checkCurrentAccount: suspend () -> Unit,
    ): TranslationModelCatalogResult {
        OpenAiEndpointAddress.parse(account.baseUrl, account.allowLocalHttp)
        checkCurrentAccount()
        val secret = secretStore.getApiKey(account.secretRef)
        val key = try {
            account.toKey(secret)
        } finally {
            secret.fill('\u0000')
        }
        val previous = cache[key]
        if (!forceRefresh && previous != null && clock.millis() - previous.fetchedAt < cacheTtlMillis) {
            return result(previous)
        }
        val request = checkNotNull(pending.compute(key) { _, existing ->
            (existing?.takeUnless { it.state.value is RefreshState.Completed } ?: Refresh()).also { it.callers++ }
        })
        try {
            while (true) {
                val state = request.state.first { it != RefreshState.Running }
                checkCurrentAccount()
                if (state is RefreshState.Completed) return state.result.getOrThrow()
                if (!request.state.compareAndSet(RefreshState.Waiting, RefreshState.Running)) continue
                try {
                    val currentSecret = secretStore.getApiKey(account.secretRef)
                    try {
                        check(account.toKey(currentSecret) == key) { "翻译配置已更改" }
                        currentCoroutineContext().ensureActive()
                        val outcome = try {
                            Result.success(refresh(account, currentSecret, key, cache[key]))
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            Result.failure(failure)
                        }
                        request.state.value = RefreshState.Completed(outcome)
                        return outcome.getOrThrow()
                    } finally {
                        currentSecret.fill('\u0000')
                    }
                } finally {
                    // 执行者提前退出时，仍可由其他等待页面接手同一刷新。
                    request.state.compareAndSet(RefreshState.Running, RefreshState.Waiting)
                }
            }
        } finally {
            pending.computeIfPresent(key) { _, current ->
                if (current === request && (--request.callers == 0 || request.state.value is RefreshState.Completed)) null
                else current
            }
        }
    }

    private suspend fun refresh(
        account: TranslationAccount,
        secret: CharArray,
        key: Key,
        previous: Cached?,
    ): TranslationModelCatalogResult {
        return try {
            // 协议没有通用 Models API 时，不把实现细节委托给发现器或发送不匹配请求。
            val models = if (account.protocol in protocolsWithoutGenericModelDiscovery) {
                null
            } else {
                discovery.discover(account, secret)
            }
            if (models == null) {
                val retained = previous ?: Cached(emptyList(), 0L)
                TranslationModelCatalogResult(
                    models = retained.models,
                    fetchedAtEpochMillis = previous?.fetchedAt,
                    isStale = previous != null,
                    discoverySupported = false,
                    warning = "此协议没有通用模型发现接口，可手动输入模型 ID。",
                )
            } else {
                val metadata = try {
                    metadataSource.getMetadata(account.providerId, models.mapTo(mutableSetOf()) { it.id })
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    emptyMap()
                }
                val enriched = models.map { model ->
                    val details = metadata[model.id] ?: return@map model
                    model.copy(
                        displayName = model.displayName ?: details.displayName,
                        supportsTextTranslation = model.supportsTextTranslation ?: details.supportsTextTranslation,
                        contextLength = model.contextLength ?: details.contextLength,
                        referenceInputPrice = details.referenceInputPrice,
                        referenceOutputPrice = details.referenceOutputPrice,
                        referencePriceSource = if (details.referenceInputPrice != null || details.referenceOutputPrice != null) "Models.dev" else null,
                    )
                }
                currentCoroutineContext().ensureActive()
                val updated = Cached(enriched, clock.millis())
                cache[key] = updated
                result(updated)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (previous != null) {
                val stale = cache.computeIfPresent(key) { _, cached -> cached.copy(refreshFailed = true) }
                    ?: previous.copy(refreshFailed = true)
                result(stale)
            } else {
                throw IllegalStateException("模型列表获取失败；可稍后重试或手动输入模型 ID。")
            }
        }
    }

    override suspend fun addManualModel(account: TranslationAccount, modelId: String): TranslationModelOption {
        OpenAiEndpointAddress.parse(account.baseUrl, account.allowLocalHttp)
        require(modelId.isNotBlank()) { "模型 ID 不能为空" }
        val option = TranslationModelOption(modelId.trim(), account.providerId, account.serviceRegionId, isManual = true)
        val secret = secretStore.getApiKey(account.secretRef)
        val key = account.toKey(secret)
        secret.fill('\u0000')
        cache.compute(key) { _, value ->
            val current = value ?: Cached(emptyList(), 0L)
            current.copy(models = (current.models.filterNot { it.id == option.id } + option).sortedBy { it.id })
        }
        return option
    }

    private fun TranslationAccount.toKey(secret: CharArray) = Key(
        id, providerId, serviceRegionId, baseUrl, protocol, sha256(secret), configVersion,
    )

    private fun result(cached: Cached) = TranslationModelCatalogResult(
        cached.models, cached.fetchedAt, cached.refreshFailed, true,
        if (cached.refreshFailed) "刷新失败，显示上次成功获取的模型列表。" else null,
    )

    private fun sha256(secret: CharArray): String {
        val bytes = secret.concatToString().toByteArray(Charsets.UTF_8)
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            .also { bytes.fill(0) }
    }

    companion object {
        const val DEFAULT_CACHE_TTL_MILLIS = 24L * 60 * 60 * 1000
        private val protocolsWithoutGenericModelDiscovery = setOf(
            TranslationProtocol.ANTHROPIC_MESSAGES,
        )
    }
}
