package com.thirtydegreesray.openhub.translation

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import java.security.MessageDigest
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap

data class TranslationCacheKey(
    val githubAccountId: String,
    val contentScope: String,
    val visibility: TranslationVisibility,
    val accountId: String,
    val providerId: String,
    val serviceRegionId: String,
    val baseUrl: String,
    val protocol: TranslationProtocol,
    val sourceHash: String,
    val sourceLanguageTag: String?,
    val targetLanguageTag: String,
    val maxOutputTokens: Int,
    val modelName: String,
    val configVersion: Long,
)

interface TranslationCache {
    fun get(key: TranslationCacheKey): TranslationResult?
    fun put(key: TranslationCacheKey, result: TranslationResult)
    fun clear()
}

/** 有界 LRU 内存缓存，避免无界增长；持久化数据库适配器可后续替换此接口。 */
class BoundedTranslationCache(private val maxEntries: Int = 256) : TranslationCache {
    private val entries = object : LinkedHashMap<TranslationCacheKey, TranslationResult>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<TranslationCacheKey, TranslationResult>?): Boolean =
            size > maxEntries
    }

    init {
        require(maxEntries > 0)
    }

    @Synchronized
    override fun get(key: TranslationCacheKey): TranslationResult? = entries[key]

    @Synchronized
    override fun put(key: TranslationCacheKey, result: TranslationResult) {
        entries[key] = result
    }

    @Synchronized
    override fun clear() = entries.clear()
}

/** 缓存请求并合并同时发起的相同翻译，避免重复调用可能计费的服务。 */
class TranslationRepository(
    private val provider: TranslationProvider,
    private val cache: TranslationCache,
) {
    private val pending = ConcurrentHashMap<TranslationCacheKey, CompletableDeferred<TranslationResult>>()

    suspend fun translate(request: TranslationRequest, forceRefresh: Boolean = false): TranslationResult {
        request.requireContentAuthorization()
        if (request.account.protocol != TranslationProtocol.GOOGLE_ML_KIT && request.account.protocol != TranslationProtocol.GOOGLE_TRANSLATE_WEB) {
            OpenAiEndpointAddress.parse(request.account.baseUrl, request.account.allowLocalHttp)
        }
        val key = request.cacheKey()
        if (!forceRefresh) cache.get(key)?.let { return it }

        val created = CompletableDeferred<TranslationResult>()
        val existing = pending.putIfAbsent(key, created)
        if (existing != null) return existing.await()

        try {
            if (!forceRefresh) cache.get(key)?.let {
                created.complete(it)
                return it
            }
            val result = provider.translate(request)
            cache.put(key, result)
            created.complete(result)
            return result
        } catch (cancelled: CancellationException) {
            created.cancel(cancelled)
            throw cancelled
        } catch (failure: Throwable) {
            created.completeExceptionally(failure)
            throw failure
        } finally {
            pending.remove(key, created)
        }
    }

    private fun TranslationRequest.cacheKey() = TranslationCacheKey(
        githubAccountId = source.githubAccountId,
        contentScope = source.contentScope,
        visibility = source.visibility,
        accountId = account.id,
        providerId = account.providerId,
        serviceRegionId = account.serviceRegionId,
        baseUrl = account.baseUrl,
        protocol = account.protocol,
        sourceHash = sha256(text),
        sourceLanguageTag = sourceLanguageTag,
        targetLanguageTag = targetLanguageTag,
        maxOutputTokens = maxOutputTokens,
        modelName = account.modelName,
        configVersion = account.configVersion,
    )

    private fun sha256(text: String): String = MessageDigest.getInstance("SHA-256")
        .digest(text.toByteArray(Charsets.UTF_8))
        .joinToString(separator = "") { "%02x".format(it) }
}
