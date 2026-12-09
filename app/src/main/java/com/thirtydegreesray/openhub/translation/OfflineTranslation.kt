package com.thirtydegreesray.openhub.translation

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Google ML Kit 端侧翻译；用户确认后只在 Wi-Fi 下下载缺失模型。 */
internal object OfflineTranslation {
    suspend fun translate(original: String, protectedText: String, targetTag: String): String {
        val locale = Locale.forLanguageTag(targetTag)
        require(!(locale.language == "zh" && (locale.script.equals("Hant", true) || locale.country in setOf("TW", "HK", "MO")))) {
            "离线引擎暂不支持繁体中文目标语言"
        }
        val target = TranslateLanguage.fromLanguageTag(targetTag) ?: error("离线引擎不支持目标语言")
        val identifier = LanguageIdentification.getClient()
        val sourceTag = try { identifier.identifyLanguage(original).await() } finally { identifier.close() }
        val source = TranslateLanguage.fromLanguageTag(sourceTag) ?: error("无法识别源语言或离线引擎不支持该语言")
        if (source == target) return protectedText
        val translator = Translation.getClient(TranslatorOptions.Builder()
            .setSourceLanguage(source).setTargetLanguage(target).build())
        try {
            translator.downloadModelIfNeeded(DownloadConditions.Builder().requireWifi().build()).await()
            return translator.translate(protectedText).await()
        } finally {
            translator.close()
        }
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { value -> if (continuation.isActive) continuation.resume(value) }
        addOnFailureListener { error -> if (continuation.isActive) continuation.resumeWithException(error) }
        addOnCanceledListener { continuation.cancel() }
    }
}
