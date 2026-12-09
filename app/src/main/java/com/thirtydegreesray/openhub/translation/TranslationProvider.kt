package com.thirtydegreesray.openhub.translation

/** UI 仅依赖该接口，不依赖 Koog 或供应商协议。 */
fun interface TranslationProvider {
    suspend fun translate(request: TranslationRequest): TranslationResult
}

/** 密钥实现应由 Android Keystore 支撑的凭据层提供，不得落入普通设置或日志。 */
fun interface TranslationSecretStore {
    suspend fun getApiKey(secretRef: String): CharArray
}
