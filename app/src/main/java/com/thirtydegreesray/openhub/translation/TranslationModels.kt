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
    val providerId: String,
    val serviceRegionId: String,
    val baseUrl: String,
    val modelName: String,
    val protocol: TranslationProtocol,
    val secretRef: String,
    val configVersion: Long,
    val allowLocalHttp: Boolean = false,
)

data class TranslationRequest(
    val account: TranslationAccount,
    val text: String,
    val sourceLanguageTag: String?,
    val targetLanguageTag: String,
    val maxOutputTokens: Int,
) {
    init {
        require(text.isNotBlank()) { "待翻译内容不能为空" }
        require(targetLanguageTag.isNotBlank()) { "目标语言不能为空" }
        require(maxOutputTokens in 1..65_536) { "输出 Token 上限超出范围" }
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
