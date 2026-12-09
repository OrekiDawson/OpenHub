package com.thirtydegreesray.openhub.translation

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import java.security.MessageDigest
import java.util.LinkedHashMap
import kotlin.coroutines.coroutineContext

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
    fun remove(key: TranslationCacheKey, expected: TranslationResult)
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
    override fun remove(key: TranslationCacheKey, expected: TranslationResult) {
        if (entries[key] === expected) entries.remove(key)
    }

    @Synchronized
    override fun clear() = entries.clear()
}

/** 缓存请求并合并同时发起的相同翻译，避免重复调用可能计费的服务。 */
class TranslationRepository(
    private val provider: TranslationProvider,
    private val cache: TranslationCache,
) {
    private val pending = mutableMapOf<TranslationCacheKey, CompletableDeferred<TranslationResult>>()

    suspend fun translate(
        request: TranslationRequest,
        forceRefresh: Boolean = false,
        validateResult: (TranslationResult) -> Unit = {},
    ): TranslationResult {
        request.requireContentAuthorization()
        if (request.account.protocol != TranslationProtocol.GOOGLE_ML_KIT && request.account.protocol != TranslationProtocol.GOOGLE_TRANSLATE_WEB) {
            OpenAiEndpointAddress.parse(request.account.baseUrl, request.account.allowLocalHttp)
        }
        val key = request.cacheKey()
        val created = CompletableDeferred<TranslationResult>()
        val existing = synchronized(pending) {
            if (!forceRefresh) cache.get(key)?.let { cached ->
                try {
                    validateResult(cached)
                    return cached
                } catch (_: IllegalArgumentException) {
                    cache.remove(key, cached)
                }
            }
            // 登记后必定实际翻译，重译可安全复用正在进行的请求。
            pending.putIfAbsent(key, created)
        }
        if (existing != null) {
            val result = existing.await()
            try {
                validateResult(result)
            } catch (failure: IllegalArgumentException) {
                cache.remove(key, result)
                throw failure
            }
            return result
        }

        try {
            val result = provider.translate(request)
            validateResult(result)
            coroutineContext[TranslationUsage]?.record(result)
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
            synchronized(pending) { pending.remove(key) }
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
        maxOutputTokens = outputTokenLimit,
        modelName = account.modelName,
        configVersion = account.configVersion,
    )

    private fun sha256(text: String): String = MessageDigest.getInstance("SHA-256")
        .digest(text.toByteArray(Charsets.UTF_8))
        .joinToString(separator = "") { "%02x".format(it) }
}
