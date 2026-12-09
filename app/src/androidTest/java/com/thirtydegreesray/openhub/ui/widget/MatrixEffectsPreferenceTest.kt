package com.thirtydegreesray.openhub.ui.widget

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inspector.WindowInspector
import android.widget.TextView
import android.view.ContextThemeWrapper
import androidx.appcompat.R as AppCompatResources
import androidx.core.view.children
import androidx.preference.PreferenceManager
import androidx.lifecycle.LifecycleRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.thirtydegreesray.openhub.AppData
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.dao.AuthUser
import com.thirtydegreesray.openhub.mvp.model.User
import com.thirtydegreesray.openhub.ui.activity.SettingsActivity
import com.thirtydegreesray.openhub.ui.fragment.SettingsFragment
import com.thirtydegreesray.openhub.util.MatrixScreen
import java.util.UUID
import java.util.concurrent.FutureTask
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MatrixEffectsPreferenceTest {
    @Test
    fun 雨幕预览在确认前不修改设置且能保存默认值() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val app = AppData.INSTANCE
        val oldUser = app.loggedUser
        val oldAuth = app.authUser
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val originalToggle = prefs.all[MatrixScreen.PREF_ENABLED] as? Boolean
        val original = MatrixRainOptions.read(context)
        val initial = MatrixRainOptions(speed = 75)
        val automation = instrumentation.uiAutomation
        val info = automation.serviceInfo
        info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
            AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        automation.serviceInfo = info
        var page: SettingsActivity? = null
        var settingsTaskId: Int? = null
        val lifecycleMonitor = ActivityLifecycleMonitorRegistry.getInstance()
        try {
            instrumentation.runOnMainSync {
                prefs.edit().putBoolean(MatrixScreen.PREF_ENABLED, false).commit()
                initial.save(context)
                app.authUser = AuthUser().apply { loginId = "matrix-test" }
                app.loggedUser = User().apply { id = "matrix-test"; login = "matrix-test" }
            }
            val first = instrumentation.startActivitySync(
                Intent(context, SettingsActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK),
            ) as SettingsActivity
            page = first
            settingsTaskId = first.taskId
            fun settings(activity: SettingsActivity) =
                activity.supportFragmentManager.fragments.filterIsInstance<SettingsFragment>().singleOrNull()

            waitFor("设置页未加载") {
                var opened = false
                instrumentation.runOnMainSync {
                    settings(first)?.findPreference<MatrixEffectsPreference>(MatrixScreen.PREF_ENABLED)?.let { toggle ->
                        toggle.performClick()
                        opened = true
                    }
                }
                opened
            }
            fun awaitRecreated(previous: SettingsActivity, message: String, stages: List<Stage>) {
                waitFor(message) {
                    instrumentation.runOnMainSync {
                        stages.asSequence()
                            .flatMap { lifecycleMonitor.getActivitiesInStage(it).asSequence() }
                            .filterIsInstance<SettingsActivity>()
                            .firstOrNull { it.taskId == settingsTaskId && it !== previous }?.let { page = it }
                    }
                    page !== previous
                }
            }
            awaitRecreated(first, "打开 Matrix 后设置页未重建", listOf(Stage.RESUMED))
            val activity = requireNotNull(page)
            val registry = activity.lifecycle as LifecycleRegistry
            var observerCount = 0
            fun openPreview() {
                instrumentation.runUiCheck {
                    val preference = requireNotNull(settings(activity)?.findPreference<MatrixRainPreference>("matrixRainOptions"))
                    check(preference.isEnabled)
                    observerCount = registry.observerCount
                    preference.performClick()
                }
            }

            fun previewControls(label: Int): List<AccessibilityNodeInfo> {
                val title = activity.getString(label)
                val previewTitle = activity.getString(R.string.matrix_rain_title)
                val previewRoot = automation.windows.sortedByDescending { it.layer }.mapNotNull { it.root }.firstOrNull { windowRoot ->
                    windowRoot.findAccessibilityNodeInfosByText(previewTitle).any {
                        it.isVisibleToUser && it.text?.toString() == previewTitle &&
                            it.viewIdResourceName?.endsWith(":id/alertTitle") == true
                    }
                }
                return previewRoot?.findAccessibilityNodeInfosByText(title).orEmpty().filter {
                    it.isVisibleToUser && (it.text?.toString() == title || it.contentDescription?.toString() == title)
                }
            }

            fun action(label: Int, id: Int = AccessibilityNodeInfo.ACTION_CLICK, args: Bundle? = null) {
                waitFor("雨幕控件不可操作：${activity.getString(label)}") {
                    previewControls(label).any { it.performAction(id, args) }
                }
            }

            fun findRain(view: View): MatrixRainView? = when (view) {
                is MatrixRainView -> view
                is ViewGroup -> view.children.firstNotNullOfOrNull(::findRain)
                else -> null
            }

            fun verifySpeed(expected: Int) {
                waitFor("预览雨幕速度未更新到 $expected") {
                    previewControls(R.string.matrix_rain_speed).any { it.rangeInfo?.current == expected.toFloat() }
                }
                instrumentation.runUiCheck {
                    val title = activity.getString(R.string.matrix_rain_title)
                    val window = WindowInspector.getGlobalWindowViews().single {
                        it.findViewById<TextView>(AppCompatResources.id.alertTitle)?.text?.toString() == title
                    }
                    val rainView = requireNotNull(findRain(window))
                    val renderer = MatrixRainView::class.java
                    val motion = renderer.getDeclaredField("motion").apply { isAccessible = true }
                    assertEquals(expected, (motion.get(rainView) as MatrixRainOptions).speed)

                    // 将一滴雨置于不会触发重置的位置，验证实际步进距离。
                    val head = renderer.getDeclaredField("head").apply { isAccessible = true }.get(rainView) as FloatArray
                    val speed = renderer.getDeclaredField("speed").apply { isAccessible = true }.get(rainView) as FloatArray
                    check(head.isNotEmpty() && speed[0] > 0)
                    val previous = head[0]
                    head[0] = 0f
                    try {
                        val step = renderer.getDeclaredMethod("step", Float::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                            .apply { isAccessible = true }
                        step.invoke(rainView, 0.1f, 30)
                        assertEquals(speed[0] * 0.1f * expected / 100, head[0], 0.0001f)
                    } finally {
                        head[0] = previous
                    }
                }
            }
            openPreview()
            action(R.string.matrix_rain_speed, AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id,
                Bundle().apply { putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, 160f) })
            verifySpeed(160)
            assertEquals(initial, MatrixRainOptions.read(context))
            action(R.string.cancel)
            waitFor("取消后雨幕观察者未注销") {
                var removed = false
                instrumentation.runOnMainSync { removed = registry.observerCount == observerCount }
                removed
            }
            assertEquals(initial, MatrixRainOptions.read(context))

            openPreview()
            action(R.string.accent_reset)
            verifySpeed(MatrixRainOptions().speed)
            assertEquals(initial, MatrixRainOptions.read(context))
            action(R.string.save)
            waitFor("未保存恢复的默认值") { MatrixRainOptions.read(context) == MatrixRainOptions() }
            awaitRecreated(activity, "保存雨幕配置后设置页未重建",
                listOf(Stage.RESUMED, Stage.CREATED, Stage.STARTED, Stage.PAUSED, Stage.STOPPED, Stage.RESTARTED))
            val enabledPage = requireNotNull(page)
            val animationRunning = MatrixRainView::class.java.getDeclaredField("running").apply { isAccessible = true }
            var oldRain: MatrixRainView? = null
            waitFor("保存后未找到正在运行的雨幕或可操作的 Matrix 总开关") {
                instrumentation.runUiCheck {
                    if (lifecycleMonitor.getLifecycleStageOf(enabledPage) != Stage.RESUMED) return@runUiCheck false
                    val toggle = settings(enabledPage)?.findPreference<MatrixEffectsPreference>(MatrixScreen.PREF_ENABLED)
                        ?: return@runUiCheck false
                    assertTrue(toggle.isChecked)
                    val activeRain = findRain(enabledPage.window.decorView) ?: return@runUiCheck false
                    if (!animationRunning.getBoolean(activeRain)) return@runUiCheck false
                    oldRain = activeRain
                    toggle.performClick()
                    true
                }
            }
            awaitRecreated(enabledPage, "关闭 Matrix 后设置页未重建", listOf(Stage.RESUMED))
            waitFor("关闭 Matrix 后旧雨幕仍在运行或新页面仍在绘制雨幕") {
                instrumentation.runUiCheck {
                    val disabledPage = requireNotNull(page)
                    val detachedRain = requireNotNull(oldRain)
                    val rainPreviewPreference = settings(disabledPage)
                        ?.findPreference<MatrixRainPreference>("matrixRainOptions")
                    !detachedRain.isAttachedToWindow && !animationRunning.getBoolean(detachedRain) &&
                        findRain(disabledPage.window.decorView) == null && rainPreviewPreference?.isEnabled == false
                }
            }
            assertFalse(MatrixScreen.isOn(context))
        } finally {
            instrumentation.runOnMainSync {
                page?.finishAndRemoveTask()
                val editor = prefs.edit()
                if (originalToggle == null) editor.remove(MatrixScreen.PREF_ENABLED)
                else editor.putBoolean(MatrixScreen.PREF_ENABLED, originalToggle)
                editor.commit()
                original.save(context)
                app.loggedUser = oldUser
                app.authUser = oldAuth
            }
        }
    }

    // 在测试线程重新抛出断言或反射错误，确保 finally 有机会恢复设置和测试账号。
    private fun <T> Instrumentation.runUiCheck(action: () -> T): T {
        val task = FutureTask(action)
        runOnMainSync(task)
        return task.get()
    }

    private fun waitFor(message: String, ready: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 12_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (ready()) return
            SystemClock.sleep(100)
        }
        error(message)
    }

    @Test
    fun settingsSwitchPersistsOnlyAcceptedChanges() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext
        val testName = "matrix-preference-test-${UUID.randomUUID()}"
        val context = ContextThemeWrapper(app, AppCompatResources.style.Theme_AppCompat)
        try {
            instrumentation.runOnMainSync {
                val manager = PreferenceManager(context).apply { sharedPreferencesName = testName }
                val screen = manager.inflateFromResource(context, R.xml.settings, null)
                val toggle = screen.findPreference<MatrixEffectsPreference>(MatrixScreen.PREF_ENABLED)
                assertNotNull("Matrix switch must come from the actual Settings XML", toggle)
                requireNotNull(toggle)
                val preferences = requireNotNull(manager.sharedPreferences)
                assertFalse(toggle.isChecked)
                assertFalse(preferences.getBoolean(MatrixScreen.PREF_ENABLED, false))

                toggle.onPreferenceChangeListener = androidx.preference.Preference.OnPreferenceChangeListener { _, _ -> false }
                toggle.performClick()
                assertFalse(toggle.isChecked)
                assertFalse(preferences.getBoolean(MatrixScreen.PREF_ENABLED, false))

                toggle.onPreferenceChangeListener = null
                toggle.performClick()
                assertTrue(toggle.isChecked)
                assertTrue(preferences.getBoolean(MatrixScreen.PREF_ENABLED, false))

                val reopened = PreferenceManager(context).apply { sharedPreferencesName = testName }
                    .inflateFromResource(context, R.xml.settings, null)
                    .findPreference<MatrixEffectsPreference>(MatrixScreen.PREF_ENABLED)
                assertTrue(requireNotNull(reopened).isChecked)
                reopened.performClick()
                assertFalse(preferences.getBoolean(MatrixScreen.PREF_ENABLED, true))
            }
        } finally {
            app.deleteSharedPreferences(testName)
        }
    }
}
