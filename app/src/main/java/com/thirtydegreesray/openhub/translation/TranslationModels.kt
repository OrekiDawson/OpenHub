package com.thirtydegreesray.openhub.translation

/** 翻译请求使用的协议，不包含供应商或地区选择。 */
enum class TranslationProtocol {
    OPENAI_AUTO,
    OPENAI_CHAT_COMPLETIONS,
    OPENAI_RESPONSES,
    ANTHROPIC_MESSAGES,
    GEMINI_NATIVE,
    GOOGLE_ML_KIT,
    GOOGLE_TRANSLATE_WEB,
}

/** 仅保存密钥引用；API Key 由独立安全存储在调用时提供。 */
data class TranslationAccount(
    val id: String,
    val githubAccountId: String,
    val providerId: String,
    val serviceRegionId: String,
    val baseUrl: String,
    val modelName: String,
    val protocol: TranslationProtocol,
    val secretRef: String,
    val configVersion: Long,
    val allowLocalHttp: Boolean = false,
)

enum class TranslationVisibility { PUBLIC, PRIVATE, UNKNOWN }

data class TranslationSource(
    val githubAccountId: String,
    val contentScope: String,
    val visibility: TranslationVisibility,
) {
    init {
        require(githubAccountId.isNotBlank() && contentScope.isNotBlank()) { "翻译来源的账号和内容范围不能为空" }
    }
}

/** 授权绑定 GitHub 账号、翻译账号和完整端点；配置变化后须重新授权。 */
data class PrivateContentConsent(
    val githubAccountId: String,
    val translationAccountId: String,
    val providerId: String,
    val serviceRegionId: String,
    val baseUrl: String,
    val configVersion: Long,
)

data class TranslationRequest(
    val account: TranslationAccount,
    val text: String,
    val sourceLanguageTag: String?,
    val targetLanguageTag: String,
    val maxOutputTokens: Int,
    val source: TranslationSource,
    val privateContentConsent: PrivateContentConsent? = null,
) {
    init {
        require(text.isNotBlank()) { "待翻译内容不能为空" }
        require(targetLanguageTag.isNotBlank()) { "目标语言不能为空" }
        require(maxOutputTokens in 1..65_536) { "输出 Token 上限超出范围" }
    }

    fun requireContentAuthorization() {
        require(source.githubAccountId == account.githubAccountId) { "翻译配置与当前 GitHub 账号不匹配" }
        if (source.visibility == TranslationVisibility.PUBLIC || account.protocol == TranslationProtocol.GOOGLE_ML_KIT) return
        require(privateContentConsent == PrivateContentConsent(
            source.githubAccountId, account.id, account.providerId, account.serviceRegionId,
            account.baseUrl, account.configVersion,
        )) { "发送私有或可见性未知的内容前必须取得当前账号和服务的授权" }
    }
}

data class TranslationResult(
    val text: String,
    val providerId: String,
    val modelName: String,
    val protocol: TranslationProtocol,
    val inputTokens: Long? = null,
    val outputTokens: Long? = null,
)
