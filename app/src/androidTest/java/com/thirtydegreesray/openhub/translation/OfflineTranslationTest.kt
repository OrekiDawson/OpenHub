package com.thirtydegreesray.openhub.translation

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.mlkit.common.model.DownloadConditions
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineTranslationTest {
    @Test
    fun 繁体中文不误用简体模型() {
        assertTrue(OfflineTranslation.supportsTarget("zh-Hans-CN"))
        assertTrue(OfflineTranslation.supportsTarget("en-US"))
        for (tag in listOf("zh-Hant-TW", "zh-TW", "zh-HK", "zh-MO")) {
            assertFalse(OfflineTranslation.supportsTarget(tag))
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { OfflineTranslation.translate("hello world", "hello world", tag, DownloadConditions.Builder().requireWifi().build()) }
            }
        }
    }

    @Test
    fun 英文简介可在设备翻译成西班牙语() = runBlocking {
        val text = "This repository contains a simple application for reading books."
        val translated = withTimeout(180_000) { OfflineTranslation.translate(text, text, "es", DownloadConditions.Builder().requireWifi().build()) }
        assertFalse(translated.isBlank())
        assertNotEquals(text, translated)
    }

    @Test
    fun 使用简体应用语言标签翻译英文简介() = runBlocking {
        val text = "This application helps you read books."
        val translated = withTimeout(180_000) {
            OfflineTranslation.translate(text, text, "zh-Hans-CN", DownloadConditions.Builder().requireWifi().build())
        }
        assertTrue(translated.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN })
    }

    @Test
    fun 繁体正文转为简体并保留Markdown代码和链接目标() = runBlocking {
        val prose = "這個應用程式可以離線翻譯文字，請閱讀專案說明瞭解詳情。"
        val protectedAndJapanese = "\n\n[專案說明](https://example.com/說明) `繁體`" +
            "\n\n図書館で日本語の本を読むことができます。"
        val markdown = prose + protectedAndJapanese
        val document = ProtectedMarkdown.create(markdown)
        val translated = withTimeout(30_000) {
            OfflineTranslation.translateFragments(
                prose, document.fragments, "zh-Hans-CN",
                DownloadConditions.Builder().requireWifi().build(),
            ) { true }
        }
        assertEquals(
            "这个应用程式可以离线翻译文字，请阅读专案说明了解详情。" + protectedAndJapanese,
            document.restore(translated),
        )
    }
}
