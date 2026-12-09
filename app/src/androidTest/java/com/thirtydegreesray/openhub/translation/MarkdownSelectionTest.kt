package com.thirtydegreesray.openhub.translation

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thirtydegreesray.openhub.AppData
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.dao.AuthUser
import com.thirtydegreesray.openhub.mvp.model.User
import com.thirtydegreesray.openhub.ui.activity.ViewerActivity
import com.thirtydegreesray.openhub.ui.widget.webview.CodeWebView
import org.json.JSONArray
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class MarkdownSelectionTest {
    @Test
    fun 长按正文或选中密集节点后可翻译正文() {
        val test = InstrumentationRegistry.getInstrumentation()
        val automation = test.uiAutomation
        val info = automation.serviceInfo
        info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        automation.serviceInfo = info
        val oldAuth = AppData.INSTANCE.authUser
        val oldUser = AppData.INSTANCE.loggedUser
        val context = test.targetContext
        test.runOnMainSync {
            AppData.INSTANCE.authUser = AuthUser().apply { loginId = "selection-test" }
            AppData.INSTANCE.loggedUser = User().apply { id = "selection-test"; login = "selection-test" }
        }
        val activity = test.startActivitySync(Intent(context, ViewerActivity::class.java)
            .putExtra("viewerType", ViewerActivity.ViewerType.MarkDown)
            .putExtra("title", "Selection test")
            .putExtra("source", "<p id='sample'>Alphabetical prose for translation.</p><pre><code>keep_code</code></pre>")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            val web = activity.findViewById<CodeWebView>(R.id.web_view)
            val touch = AtomicReference<IntArray>()
            waitUntil {
                test.runOnMainSync {
                    web.evaluateJavascript(
                        "(() => {const node=document.querySelector('#sample'); if(!node || document.readyState !== 'complete')return null;" +
                            "const r=document.createRange();r.setStart(node.firstChild,1);r.setEnd(node.firstChild,4);" +
                            "const b=r.getBoundingClientRect();return [b.left+b.width/2,b.top+b.height/2];})()",
                    ) { result ->
                        if (result.startsWith("[")) {
                            val coords = JSONArray(result)
                            val offset = IntArray(2)
                            web.getLocationOnScreen(offset)
                            val scale = web.resources.displayMetrics.density
                            touch.set(intArrayOf(offset[0] + (coords.getDouble(0) * scale).toInt(),
                                offset[1] + (coords.getDouble(1) * scale).toInt()))
                        }
                    }
                }
                touch.get() != null
            }
            val (x, y) = touch.get()
            test.waitForIdleSync()
            val down = SystemClock.uptimeMillis()
            fun sendTouch(action: Int) {
                val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x.toFloat(), y.toFloat(), 0)
                try {
                    event.source = InputDevice.SOURCE_TOUCHSCREEN
                    test.sendPointerSync(event)
                } finally {
                    event.recycle()
                }
            }
            sendTouch(MotionEvent.ACTION_DOWN)
            SystemClock.sleep(ViewConfiguration.getLongPressTimeout().toLong() + 350)
            sendTouch(MotionEvent.ACTION_UP)
            val selection = AtomicReference<String>()
            waitUntil("长按坐标 $x,$y 后未选中正文") {
                test.runOnMainSync {
                    web.evaluateJavascript("window.getSelection().toString()") { selection.set(it) }
                }
                selection.get()?.contains("Alphabetical") == true
            }
            fun find(label: String): AccessibilityNodeInfo? = automation.windows.asSequence().mapNotNull { it.root }
                .flatMap { it.findAccessibilityNodeInfosByText(label).asSequence() }
                .firstOrNull { it.isVisibleToUser &&
                    (it.text?.toString().equals(label, ignoreCase = true) || it.contentDescription?.toString().equals(label, ignoreCase = true)) }
            fun click(label: String): Boolean {
                var node = find(label)
                while (node != null && !node.isClickable) node = node.parent
                return node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
            }
            val label = activity.getString(R.string.translation_select_text)
            fun visibleActions(): List<String> {
                fun labels(node: AccessibilityNodeInfo): List<String> =
                    listOfNotNull(node.text?.toString(), node.contentDescription?.toString()) +
                        (0 until node.childCount).flatMap { node.getChild(it)?.let(::labels).orEmpty() }
                return automation.windows.mapNotNull { it.root }.flatMap(::labels)
            }
            waitUntil("工具栏未出现翻译操作，菜单=${visibleActions()}") { click(label) }
            waitUntil { click(activity.getString(R.string.translation_google_web_engine)) }
            waitUntil { find(activity.getString(R.string.translation_selection_google_confirmation)) != null }
            waitUntil { click(activity.getString(R.string.cancel)) }

            val denseSelection = AtomicReference<String>()
            test.runOnMainSync {
                web.evaluateJavascript("""(() => {
                    const host = document.createElement('p');
                    host.innerHTML = '<span>a</span><span></span>'.repeat(1500);
                    document.body.appendChild(host);
                    window.getSelection().selectAllChildren(host);
                })()""") {
                    web.translateSelection { selected, _ -> denseSelection.set(selected) }
                }
            }
            waitUntil("密集标记中的有效正文选区被拒绝") { denseSelection.get() == "a".repeat(1500) }
        } finally {
            test.runOnMainSync {
                activity.finish()
                AppData.INSTANCE.authUser = oldAuth
                AppData.INSTANCE.loggedUser = oldUser
            }
        }
    }

    private fun waitUntil(detail: String = "未观察到选中文字的翻译操作", condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 15_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return
            SystemClock.sleep(200)
        }
        error(detail)
    }
}
