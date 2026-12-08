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
import java.util.concurrent.LinkedBlockingQueue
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
        val hadOriginal = preferences.contains(MatrixScreen.PREF_ENABLED)
        val original = preferences.getBoolean(MatrixScreen.PREF_ENABLED, false)
        val resumed = LinkedBlockingQueue<Activity>()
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
        fun awaitNewActivity(previous: Activity?): Activity {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
            while (true) {
                val remaining = deadline - System.nanoTime()
                check(remaining > 0) { "页面重建超时" }
                val next = requireNotNull(resumed.poll(remaining, TimeUnit.NANOSECONDS))
                if (next !== previous) return next
            }
        }
        var activity: Activity? = null
        try {
            preferences.edit().putBoolean(MatrixScreen.PREF_ENABLED, false).commit()
            instrumentation.startActivitySync(
                Intent(app, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            activity = awaitNewActivity(null)
            instrumentation.runOnMainSync { assertNull(activity!!.findViewById<View>(R.id.about_version_cursor)) }
            preferences.edit().putBoolean(MatrixScreen.PREF_ENABLED, true).commit()
            instrumentation.runOnMainSync { activity!!.recreate() }
            activity = awaitNewActivity(activity)
            instrumentation.runOnMainSync { assertNotNull(activity!!.findViewById<View>(R.id.about_version_cursor)) }
            preferences.edit().putBoolean(MatrixScreen.PREF_ENABLED, false).commit()
            instrumentation.runOnMainSync { activity!!.recreate() }
            activity = awaitNewActivity(activity)
            instrumentation.runOnMainSync { assertNull(activity!!.findViewById<View>(R.id.about_version_cursor)) }
        } finally {
            instrumentation.runOnMainSync { activity?.finish() }
            app.unregisterActivityLifecycleCallbacks(callbacks)
            val editor = preferences.edit()
            if (hadOriginal) editor.putBoolean(MatrixScreen.PREF_ENABLED, original)
            else editor.remove(MatrixScreen.PREF_ENABLED)
            editor.commit()
        }
    }
}
