package com.thirtydegreesray.openhub.translation

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import android.content.Context
import android.icu.text.Transliterator
import androidx.preference.PreferenceManager
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Google ML Kit 端侧翻译；用户确认后只在 Wi-Fi 下下载缺失模型。 */
internal object OfflineTranslation {
    const val WIFI_ONLY = "translationOfflineWifiOnly"

    fun downloadConditions(context: Context): DownloadConditions {
        val builder = DownloadConditions.Builder()
        if (PreferenceManager.getDefaultSharedPreferences(context).getBoolean(WIFI_ONLY, true)) builder.requireWifi()
        return builder.build()
    }

    fun supportsTarget(targetTag: String): Boolean = resolveTarget(targetTag) != null

    private fun resolveTarget(targetTag: String): String? {
        val locale = Locale.forLanguageTag(targetTag)
        if (locale.language == "zh" && (locale.script.equals("Hant", true) || locale.country in setOf("TW", "HK", "MO"))) {
            return null
        }
        return TranslateLanguage.fromLanguageTag(targetTag)
            ?: TranslateLanguage.fromLanguageTag(locale.language)
    }

    suspend fun translate(original: String, protectedText: String, targetTag: String,
                          conditions: DownloadConditions): String =
        translateFragments(original, listOf(protectedText), targetTag, conditions) { true }.single()

    suspend fun translateFragments(
        sourceSample: String,
        fragments: List<String>,
        targetTag: String,
        conditions: DownloadConditions,
        isCurrent: suspend () -> Boolean,
    ): List<String> {
        val target = requireNotNull(resolveTarget(targetTag)) { "离线引擎不支持目标语言" }
        val identifier = LanguageIdentification.getClient()
        val source = try {
            val sourceTag = identifier.identifyLanguage(sourceSample).awaitMlKit()
            val sourceLanguage = TranslateLanguage.fromLanguageTag(sourceTag)
                ?: error("无法识别源语言或离线引擎不支持该语言")
            if (sourceLanguage == target) {
                if (target != TranslateLanguage.CHINESE) return fragments
                val toSimplified = Transliterator.getInstance("Traditional-Simplified")
                val translatedFragments = mutableMapOf<String, String>()
                return fragments.map { fragment ->
                    if (!isCurrent()) throw kotlinx.coroutines.CancellationException("翻译页面已失效")
                    translatedFragments.getOrPut(fragment) {
                        val simplified = toSimplified.transliterate(fragment)
                        // 文档可能同时包含多种语言，只转写独立识别为中文的改动片段。
                        if (simplified != fragment &&
                            identifier.identifyLanguage(fragment).awaitMlKit() == TranslateLanguage.CHINESE
                        ) simplified else fragment
                    }
                }
            }
            sourceLanguage
        } finally {
            identifier.close()
        }
        val translator = Translation.getClient(TranslatorOptions.Builder()
            .setSourceLanguage(source).setTargetLanguage(target).build())
        try {
            translator.downloadModelIfNeeded(conditions).awaitMlKit()
            return fragments.map {
                if (!isCurrent()) throw kotlinx.coroutines.CancellationException("翻译页面已失效")
                translator.translate(it).awaitMlKit()
            }
        } finally {
            translator.close()
        }
    }

}

internal suspend fun <T> Task<T>.awaitMlKit(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { value -> if (continuation.isActive) continuation.resume(value) }
    addOnFailureListener { error -> if (continuation.isActive) continuation.resumeWithException(error) }
    addOnCanceledListener { continuation.cancel() }
}
