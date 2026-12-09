package com.thirtydegreesray.openhub.translation

import android.content.res.Configuration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class TranslationLanguageTest {
    @Test
    fun 目标语言跟随页面资源而非进程默认语言() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.JAPAN)
            val configuration = Configuration(context.resources.configuration)
            configuration.setLocale(Locale.forLanguageTag("zh-Hant-TW"))
            val localized = context.createConfigurationContext(configuration)
            assertEquals("zh-Hant-TW", RepositoryDescriptionTranslation.targetLanguage(localized))
        } finally {
            Locale.setDefault(previous)
        }
    }
}
