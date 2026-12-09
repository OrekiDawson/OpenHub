package com.thirtydegreesray.openhub.ui.widget

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.view.ContextThemeWrapper
import androidx.appcompat.R as AppCompatResources
import androidx.preference.PreferenceManager
import androidx.lifecycle.LifecycleRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.ui.activity.AboutActivity
import com.thirtydegreesray.openhub.util.MatrixScreen
import java.util.UUID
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
        val original = MatrixRainOptions.read(context)
        val initial = MatrixRainOptions(speed = 75)
        initial.save(context)
        try {
            fun usePicker(actions: () -> Unit) {
                val activity = instrumentation.startActivitySync(
                    Intent(context, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ) as AboutActivity
                try {
                    var countBefore = 0
                    instrumentation.runOnMainSync {
                        countBefore = (activity.lifecycle as LifecycleRegistry).observerCount
                        val screen = PreferenceManager(activity).inflateFromResource(activity, R.xml.settings, null)
                        requireNotNull(screen.findPreference<MatrixRainPreference>("matrixRainOptions")).performClick()
                    }
                    actions()
                    // 取消后宿主还活着，预览的观察者应当已经注销。
                    instrumentation.runOnMainSync {
                        if (!activity.isDestroyed) {
                            assertEquals(countBefore, (activity.lifecycle as LifecycleRegistry).observerCount)
                        }
                    }
                } finally {
                    instrumentation.runOnMainSync {
                        if (!activity.isDestroyed) activity.finish()
                    }
                }
            }
            fun action(label: String, id: Int, args: Bundle? = null) {
                val deadline = SystemClock.uptimeMillis() + 10_000
                while (SystemClock.uptimeMillis() < deadline) {
                    val nodes = instrumentation.uiAutomation.rootInActiveWindow
                        ?.findAccessibilityNodeInfosByText(label).orEmpty()
                    if (nodes.any {
                            it.isVisibleToUser &&
                                (it.text?.toString() == label || it.contentDescription?.toString() == label) &&
                                it.performAction(id, args)
                        }) {
                        instrumentation.waitForIdleSync()
                        return
                    }
                    SystemClock.sleep(100)
                }
                error("雨幕控件不可操作：$label")
            }
            fun click(label: Int) = action(context.getString(label), AccessibilityNodeInfo.ACTION_CLICK)
            usePicker {
                action(
                    context.getString(R.string.matrix_rain_speed),
                    AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id,
                    Bundle().apply { putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, 160f) },
                )
                assertEquals(initial, MatrixRainOptions.read(context))
                click(R.string.cancel)
            }
            assertEquals(initial, MatrixRainOptions.read(context))
            usePicker {
                click(R.string.accent_reset)
                assertEquals(initial, MatrixRainOptions.read(context))
                click(R.string.save)
            }
            assertEquals(MatrixRainOptions(), MatrixRainOptions.read(context))
        } finally {
            original.save(context)
        }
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
