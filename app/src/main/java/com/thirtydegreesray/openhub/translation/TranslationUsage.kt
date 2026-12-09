package com.thirtydegreesray.openhub.translation

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** 仅记录当前预览实际启动且取得结果的云端请求。 */
internal class TranslationUsage : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<TranslationUsage>

    var hasNewRequest = false
        private set
    var inputTokens: Long? = 0
        private set
    var outputTokens: Long? = 0
        private set

    fun record(result: TranslationResult) {
        hasNewRequest = true
        inputTokens = addTokens(inputTokens, result.inputTokens)
        outputTokens = addTokens(outputTokens, result.outputTokens)
    }

    private fun addTokens(total: Long?, reported: Long?): Long? =
        if (total != null && reported != null && reported >= 0 && reported <= Long.MAX_VALUE - total) total + reported
        else null
}
