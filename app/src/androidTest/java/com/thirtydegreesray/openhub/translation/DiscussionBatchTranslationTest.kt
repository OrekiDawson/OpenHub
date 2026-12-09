package com.thirtydegreesray.openhub.translation

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.os.SystemClock
import androidx.appcompat.widget.Toolbar
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.thirtydegreesray.openhub.AppData
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.dao.AuthUser
import com.thirtydegreesray.openhub.mvp.model.User
import com.thirtydegreesray.openhub.ui.activity.DiscussionActivity
import io.reactivex.rxjava3.plugins.RxJavaPlugins
import io.reactivex.rxjava3.schedulers.TestScheduler
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DiscussionBatchTranslationTest {
    @Test
    fun 批量翻译只处理勾选的帖子和回复() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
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
        val firstBody = "La compilación del proyecto ha fallado porque falta una imagen."
        val lastBody = "El servidor devuelve un mensaje cuando termina la prueba."
        val unselectedBody = "Never translate this unselected example."
        val code = "echo preserve-this-command"
        val discussion = JsonParser.parseString(
            """{"id":"post","title":"Synthetic discussion","body":"$firstBody","author":{"login":"author-a"},
            "_comments":[{"id":"reply1","body":"$unselectedBody","author":{"login":"author-c"}},
            {"id":"reply2","body":"$lastBody","author":{"login":"author-c"}},
            {"id":"reply3","body":"~~~sh\n$code\n~~~","author":{"login":"author-d"}}]}""",
        ).asJsonObject

        var page: DiscussionActivity? = null
        try {
            RxJavaPlugins.setIoSchedulerHandler { scheduler }
            instrumentation.runOnMainSync {
                app.authUser = AuthUser().apply { loginId = "batch-test" }
                app.loggedUser = User().apply { id = "batch-test"; login = "batch-test" }
            }
            val activity = instrumentation.startActivitySync(
                DiscussionActivity.createIntent(instrumentation.targetContext, "example", "project", 1)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            ) as DiscussionActivity
            page = activity
            instrumentation.runOnMainSync {
                val type = DiscussionActivity::class.java
                type.getDeclaredField("discussion").apply { isAccessible = true }.set(activity, discussion)
                val revision = type.getDeclaredField("contentRevision").apply { isAccessible = true }.getLong(activity)
                type.getDeclaredField("renderedRevision").apply { isAccessible = true }.setLong(activity, revision)
                type.getDeclaredMethod("show", JsonObject::class.java).apply { isAccessible = true }.invoke(activity, discussion)
                activity.invalidateOptionsMenu()
                activity.findViewById<Toolbar>(R.id.toolbar).post {
                    activity.findViewById<Toolbar>(R.id.toolbar).showOverflowMenu()
                }
            }

            fun click(label: String, exact: Boolean = true) = waitFor {
                val nodes = automation.windows.sortedByDescending { it.layer }.mapNotNull { it.root }
                    .flatMap { it.findAccessibilityNodeInfosByText(label) }
                val node = nodes.firstOrNull {
                    val text = it.text?.toString().orEmpty()
                    it.isVisibleToUser && if (exact) text.equals(label, true) else text.contains(label)
                } ?: return@waitFor false
                var target = node
                while (!target.isClickable) target = target.parent ?: return@waitFor false
                target.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
            }

            fun chooseSections() {
                click(activity.getString(R.string.translation_batch_choose))
                click(firstBody, exact = false)
                click(lastBody, exact = false)
                click("4. " + activity.getString(R.string.translation_discussion_reply, "author-d"), exact = false)
                click(activity.getString(R.string.translation_batch_continue))
            }

            val lifecycle = activity.lifecycle as androidx.lifecycle.LifecycleRegistry
            var beforeChooser = 0
            instrumentation.runOnMainSync { beforeChooser = lifecycle.observerCount }
            click(activity.getString(R.string.translation_batch_choose))
            waitFor {
                var observed = false
                instrumentation.runOnMainSync { observed = lifecycle.observerCount == beforeChooser + 1 }
                observed
            }
            click(activity.getString(R.string.cancel))
            waitFor {
                var cleared = false
                instrumentation.runOnMainSync { cleared = lifecycle.observerCount == beforeChooser }
                cleared
            }
            instrumentation.runOnMainSync {
                activity.findViewById<Toolbar>(R.id.toolbar).showOverflowMenu()
            }

            chooseSections()
            click(activity.getString(R.string.translation_google_web_engine))
            waitFor {
                val message = automation.windows.mapNotNull { it.root }
                    .flatMap { it.findAccessibilityNodeInfosByText(lastBody) }
                    .firstOrNull { it.isVisibleToUser }?.text?.toString().orEmpty()
                message.contains(firstBody) && message.contains(lastBody) && !message.contains(unselectedBody) &&
                    message.contains("3. " + activity.getString(R.string.translation_discussion_reply, "author-c"))
            }
            click(activity.getString(R.string.cancel))
            instrumentation.runOnMainSync {
                activity.findViewById<Toolbar>(R.id.toolbar).showOverflowMenu()
            }
            chooseSections()
            click(activity.getString(R.string.translation_offline_engine))
            click(activity.getString(R.string.translation_send))
            val viewId = "${instrumentation.targetContext.packageName}:id/translation_preview_translated"
            var text = ""
            waitFor(timeoutMillis = 180_000) {
                text = automation.windows.mapNotNull { it.root }
                    .flatMap { it.findAccessibilityNodeInfosByViewId(viewId) }
                    .firstOrNull { it.isVisibleToUser }?.text?.toString().orEmpty()
                text.isNotEmpty()
            }
            assertTrue(text.contains("author-a"))
            assertTrue(text.contains("author-c"))
            assertTrue(text.contains(code))
            assertFalse(text.contains(unselectedBody))
            assertFalse(text.contains("2. "))
            assertFalse(text.contains(firstBody))
            assertFalse(text.contains(lastBody))

        } finally {
            instrumentation.runOnMainSync {
                page?.finish()
                app.authUser = previousAuth
                app.loggedUser = previousUser
            }
            RxJavaPlugins.setIoSchedulerHandler(previousIo)
        }
    }

    private fun waitFor(timeoutMillis: Long = 15_000, predicate: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        while (SystemClock.uptimeMillis() < deadline) {
            if (predicate()) return
            SystemClock.sleep(150)
        }
        error("未观察到批量翻译预期界面")
    }
}
