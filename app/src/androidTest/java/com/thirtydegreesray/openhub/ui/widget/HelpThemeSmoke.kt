package com.thirtydegreesray.openhub.ui.widget

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import android.webkit.WebView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thirtydegreesray.openhub.AppData
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.dao.AuthUser
import com.thirtydegreesray.openhub.mvp.model.User
import com.thirtydegreesray.openhub.ui.activity.HelpActivity
import com.thirtydegreesray.openhub.util.PrefUtils
import com.thirtydegreesray.openhub.util.SignInWatch
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class HelpThemeSmoke {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun 明暗切换后保留帮助页筛选和位置() {
        val preferences = PrefUtils.getDefaultSp()
        val previousMode = preferences.getString(PrefUtils.THEME, null)
        val oldUser = AppData.INSTANCE.loggedUser
        val oldAuth = AppData.INSTANCE.authUser
        instrumentation.runOnMainSync {
            AppData.INSTANCE.authUser = AuthUser().apply { loginId = "help-test" }
            AppData.INSTANCE.loggedUser = User().apply { id = "help-test"; login = "help-test" }
            PrefUtils.set(PrefUtils.THEME, PrefUtils.LIGHT_INDIGO)
        }
        var activity: Activity? = null
        try {
            val first = instrumentation.startActivitySync(Intent(instrumentation.targetContext, HelpActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            activity = first
            val web = first.findViewById<WebView>(R.id.help_web)
            waitUntil { js(web, "document.readyState === 'complete' && Boolean(document.getElementById('q'))") == "true" }
            js(web, """(() => {
                const searchField = document.getElementById('q');
                searchField.value = 'GitHub';
                searchField.dispatchEvent(new Event('input'));
                requestAnimationFrame(() => window.scrollTo(0, 800));
            })()""")
            waitUntil { js(web, "document.title.includes('GitHub') && window.scrollY > 0") == "true" }
            val previousScroll = js(web, "Math.round(window.scrollY)").toInt()
            instrumentation.runOnMainSync { PrefUtils.set(PrefUtils.THEME, PrefUtils.DARK); first.recreate() }
            var recreated: HelpActivity? = null
            waitUntil {
                val page = SignInWatch.resumedActivity()
                if (page is HelpActivity && page != first) recreated = page
                recreated != null
            }
            val second = requireNotNull(recreated)
            activity = second
            val restored = second.findViewById<WebView>(R.id.help_web)
            waitUntil { js(restored, "document.getElementById('q')?.value || ''") == "\"GitHub\"" }
            waitUntil { js(restored, "window.scrollY > 0") == "true" }
            assertEquals(previousScroll.toDouble(), js(restored, "Math.round(window.scrollY)").toDouble(), 25.0)
        } finally {
            instrumentation.runOnMainSync {
                activity?.finish()
                preferences.edit().putString(PrefUtils.THEME, previousMode).apply()
                AppData.INSTANCE.loggedUser = oldUser
                AppData.INSTANCE.authUser = oldAuth
            }
        }
    }

    private fun js(web: WebView, code: String): String {
        var result = ""
        val latch = CountDownLatch(1)
        instrumentation.runOnMainSync { web.evaluateJavascript(code) { value -> result = value; latch.countDown() } }
        check(latch.await(5, TimeUnit.SECONDS))
        return result
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 12_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return
            SystemClock.sleep(100)
        }
        error("帮助页状态未恢复")
    }
}
