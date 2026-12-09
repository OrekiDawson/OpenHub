package com.thirtydegreesray.openhub.translation

import android.app.LocaleManager
import android.content.Intent
import android.os.Build
import android.os.LocaleList
import android.os.SystemClock
import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thirtydegreesray.openhub.AppData
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.dao.AuthUser
import com.thirtydegreesray.openhub.mvp.model.User
import com.thirtydegreesray.openhub.ui.activity.AboutActivity
import com.thirtydegreesray.openhub.ui.activity.JobLogActivity
import com.thirtydegreesray.openhub.util.ActionsLog
import io.reactivex.rxjava3.plugins.RxJavaPlugins
import io.reactivex.rxjava3.schedulers.TestScheduler
import org.junit.Test
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.junit.Assume.assumeTrue
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class ActionsDiagnosticSmoke {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun 繁体中文诊断在确认前说明端侧引擎限制() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        val context = instrumentation.targetContext
        val localeManager = context.getSystemService(LocaleManager::class.java)
        val previousLocales = localeManager.applicationLocales
        val app = AppData.INSTANCE
        val previousAuth = app.authUser
        val previousUser = app.loggedUser
        val automation = instrumentation.uiAutomation
        val previousInfo = automation.serviceInfo
        var activity: AboutActivity? = null
        try {
            val info = automation.serviceInfo
            info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            automation.serviceInfo = info
            localeManager.applicationLocales = LocaleList.forLanguageTags("zh-Hant-TW")
            val page = instrumentation.startActivitySync(
                Intent(context, AboutActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK),
            ) as AboutActivity
            activity = page
            assertTrue(Locale.forLanguageTag(RepositoryDescriptionTranslation.targetLanguage(page)).country == "TW")
            instrumentation.runOnMainSync {
                app.authUser = AuthUser().apply { loginId = "translation-smoke" }
                app.loggedUser = User().apply { id = "translation-smoke"; login = "translation-smoke" }
                MarkdownTranslationDialog.showActionDiagnostic(page, page, "The build failed")
            }
            val notice = waitFor(page.getString(R.string.translation_offline_target_unsupported))
            val root = requireNotNull(automation.windows.firstOrNull { it.id == notice.windowId }?.root)
            val sendLabel = page.getString(R.string.translation_send)
            assertTrue(root.findAccessibilityNodeInfosByText(sendLabel).none {
                it.isClickable && it.text?.toString().equals(sendLabel, ignoreCase = true)
            })
        } finally {
            try {
                instrumentation.runOnMainSync {
                    app.authUser = previousAuth
                    app.loggedUser = previousUser
                    activity?.finishAndRemoveTask()
                }
            } finally {
                try {
                    localeManager.applicationLocales = previousLocales
                } finally {
                    automation.serviceInfo = previousInfo
                }
            }
        }
    }

    @Test
    fun 刷新日志后仍可预览有缩进的端侧译文() {
        val automation = instrumentation.uiAutomation
        val info = automation.serviceInfo
        info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
            AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        automation.serviceInfo = info
        val app = AppData.INSTANCE
        val previousAuth = app.authUser
        val previousUser = app.loggedUser
        val previousIo = RxJavaPlugins.getIoSchedulerHandler()
        val scheduler = TestScheduler()
        val warning = "La compilación del proyecto ha fallado porque falta una imagen."
        val log = ActionsLog.read("##[warning]    $warning".reader().buffered(), 100)
        var activity: JobLogActivity? = null
        try {
            RxJavaPlugins.setIoSchedulerHandler { scheduler }
            instrumentation.runOnMainSync {
                app.authUser = AuthUser().apply { loginId = "translation-smoke" }
                app.loggedUser = User().apply { id = "translation-smoke"; login = "translation-smoke" }
            }
            val page = instrumentation.startActivitySync(
                JobLogActivity.createIntent(instrumentation.targetContext, "example", "project", 1, "job", null)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            ) as JobLogActivity
            activity = page
            instrumentation.runOnMainSync {
                JobLogActivity::class.java.getDeclaredField("log").apply { isAccessible = true }.set(page, log)
                JobLogActivity::class.java.getDeclaredMethod("rebuild").apply { isAccessible = true }.invoke(page)
            }
            waitFor("    $warning")
            var translate: AccessibilityNodeInfo? = waitFor(page.getString(R.string.translation_send))
            while (translate != null && !translate.isClickable) translate = translate.parent
            check(translate?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
            val confirmation = waitFor(page.getString(R.string.translation_actions_offline_confirmation))
            instrumentation.runOnMainSync {
                val refreshed = ActionsLog.read("##[warning]    $warning\nJob completed.".reader().buffered(), 100)
                JobLogActivity::class.java.getDeclaredField("log").apply { isAccessible = true }.set(page, refreshed)
                JobLogActivity::class.java.getDeclaredMethod("rebuild").apply { isAccessible = true }.invoke(page)
            }
            val root = requireNotNull(automation.windows.firstOrNull { it.id == confirmation.windowId }?.root)
            val actionLabel = page.getString(R.string.translation_send)
            val action = root.findAccessibilityNodeInfosByText(actionLabel)
                .first { it.isVisibleToUser && it.isClickable && it.text.toString().equals(actionLabel, ignoreCase = true) }
            check(action.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            waitFor(page.getString(R.string.translation_result), timeoutMillis = 180_000)
            val testPackage = instrumentation.targetContext.packageName
            val translated = automation.windows.asSequence().mapNotNull { it.root }
                .mapNotNull { it.findAccessibilityNodeInfosByViewId("$testPackage:id/translation_preview_translated").firstOrNull() }
                .first()
            val text = translated.text.toString()
            assertTrue(text.startsWith("    "))
            assertFalse(text.contains("\\."))
            assertNotEquals(warning, text.trim())
        } finally {
            instrumentation.runOnMainSync {
                activity?.finish()
                app.authUser = previousAuth
                app.loggedUser = previousUser
            }
            RxJavaPlugins.setIoSchedulerHandler(previousIo)
        }
    }

    private fun waitFor(text: String, timeoutMillis: Long = 10_000): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        while (SystemClock.uptimeMillis() < deadline) {
            val result = instrumentation.uiAutomation.windows.asSequence().mapNotNull { it.root }
                .flatMap { it.findAccessibilityNodeInfosByText(text).asSequence() }
                .firstOrNull { it.isVisibleToUser && it.text.toString().equals(text, ignoreCase = true) }
            if (result != null) return result
            SystemClock.sleep(100)
        }
        error("未出现预期文字：$text")
    }
}
