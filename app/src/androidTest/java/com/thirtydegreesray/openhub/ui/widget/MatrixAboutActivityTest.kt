package com.thirtydegreesray.openhub.ui.widget

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.ui.activity.AboutActivity
import com.thirtydegreesray.openhub.util.MatrixScreen
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MatrixAboutActivityTest {
    @Test
    fun 页面重建后按开关显示和移除特效() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as Application
        val preferences = PreferenceManager.getDefaultSharedPreferences(app)
        val original = preferences.getBoolean(MatrixScreen.PREF_ENABLED, false)
        val resumed = ArrayBlockingQueue<Activity>(4)
        val callbacks = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) {
                if (activity is AboutActivity) resumed.offer(activity)
            }
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        }
        app.registerActivityLifecycleCallbacks(callbacks)
        var activity: Activity? = null
        try {
            preferences.edit().putBoolean(MatrixScreen.PREF_ENABLED, false).commit()
            instrumentation.startActivitySync(
                Intent(app, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            activity = requireNotNull(resumed.poll(10, TimeUnit.SECONDS))
            instrumentation.runOnMainSync { assertNull(activity!!.findViewById<View>(R.id.about_version_cursor)) }
            preferences.edit().putBoolean(MatrixScreen.PREF_ENABLED, true).commit()
            instrumentation.runOnMainSync { activity!!.recreate() }
            activity = requireNotNull(resumed.poll(10, TimeUnit.SECONDS))
            instrumentation.runOnMainSync { assertNotNull(activity!!.findViewById<View>(R.id.about_version_cursor)) }
            preferences.edit().putBoolean(MatrixScreen.PREF_ENABLED, false).commit()
            instrumentation.runOnMainSync { activity!!.recreate() }
            activity = requireNotNull(resumed.poll(10, TimeUnit.SECONDS))
            instrumentation.runOnMainSync { assertNull(activity!!.findViewById<View>(R.id.about_version_cursor)) }
        } finally {
            instrumentation.runOnMainSync { activity?.finish() }
            app.unregisterActivityLifecycleCallbacks(callbacks)
            preferences.edit().putBoolean(MatrixScreen.PREF_ENABLED, original).commit()
        }
    }
}
