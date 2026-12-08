package com.thirtydegreesray.openhub.ui.widget

import android.view.ContextThemeWrapper
import androidx.appcompat.R as AppCompatResources
import androidx.preference.PreferenceManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.util.MatrixScreen
import java.util.UUID
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MatrixEffectsPreferenceTest {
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
