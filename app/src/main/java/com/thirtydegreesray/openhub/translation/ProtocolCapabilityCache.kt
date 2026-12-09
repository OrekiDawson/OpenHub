package com.thirtydegreesray.openhub.translation

import java.util.LinkedHashMap

enum class OpenAiProtocolCapability {
    CHAT_COMPLETIONS,
    RESPONSES,
}

data class ProtocolCapabilityKey(
    val accountId: String,
    val providerId: String,
    val serviceRegionId: String,
    val baseUrl: String,
    val modelName: String,
    val configVersion: Long,
)

internal fun TranslationAccount.capabilityKey() = ProtocolCapabilityKey(
    accountId = id,
    providerId = providerId,
    serviceRegionId = serviceRegionId,
    baseUrl = baseUrl,
    modelName = modelName,
    configVersion = configVersion,
)

/** 能力按服务账号和模型隔离；配置变化后由版本号自然失效。 */
interface ProtocolCapabilityCache {
    fun get(key: ProtocolCapabilityKey): OpenAiProtocolCapability?
    fun put(key: ProtocolCapabilityKey, capability: OpenAiProtocolCapability)
    fun removeAccount(accountId: String)
}

class InMemoryProtocolCapabilityCache : ProtocolCapabilityCache {
    private val values = object : LinkedHashMap<ProtocolCapabilityKey, OpenAiProtocolCapability>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ProtocolCapabilityKey, OpenAiProtocolCapability>?): Boolean =
            size > 256
    }

    @Synchronized
    override fun get(key: ProtocolCapabilityKey): OpenAiProtocolCapability? = values[key]

    @Synchronized
    override fun put(key: ProtocolCapabilityKey, capability: OpenAiProtocolCapability) {
        values[key] = capability
    }

    @Synchronized
    override fun removeAccount(accountId: String) {
        values.keys.removeIf { it.accountId == accountId }
    }
}
