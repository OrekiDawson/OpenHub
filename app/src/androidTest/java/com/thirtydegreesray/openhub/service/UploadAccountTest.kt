package com.thirtydegreesray.openhub.service

import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thirtydegreesray.openhub.AppData
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.dao.AuthUser
import com.thirtydegreesray.openhub.mvp.model.Release
import com.thirtydegreesray.openhub.ui.activity.AboutActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UploadAccountTest {
    @Test
    fun 切换账号后系统启动的上传任务提示停止() {
        verifySessionChange { AppData.INSTANCE.authUser = secondAccount() }
    }

    @Test
    fun 切回原账号后旧上传会话仍停止() {
        verifySessionChange { first ->
            AppData.INSTANCE.authUser = secondAccount()
            AppData.INSTANCE.authUser = first
        }
    }

    @Test
    fun 同一凭据重新登录后旧上传会话仍停止() {
        verifySessionChange { first -> AppData.INSTANCE.startAuthSession(first) }
    }

    private fun secondAccount() = AuthUser("synthetic-second-token").apply { loginId = "upload-test-second" }

    private fun verifySessionChange(change: (AuthUser) -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val previous = AppData.INSTANCE.authUser
        val first = AuthUser("synthetic-first-token").apply { loginId = "upload-test-first" }
        val activity = instrumentation.startActivitySync(Intent(context, AboutActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK))
        val intercepted = object : ContextWrapper(activity) {
            override fun startForegroundService(service: Intent): ComponentName? {
                assertTrue(service.extras?.keySet().orEmpty().none { it.contains("token", true) })
                assertEquals("upload-test-first", service.getStringExtra("loginId"))
                assertEquals(AppData.INSTANCE.authSession.id(), service.getStringExtra("sessionId"))
                change(first)
                return super.startForegroundService(service)
            }
        }

        try {
            val release = Release().apply { id = "42" }
            val message = activity.getString(R.string.upload_account_changed)
            val toast = instrumentation.uiAutomation.executeAndWaitForEvent({
                instrumentation.runOnMainSync {
                    AppData.INSTANCE.authUser = first
                    UploadService.writeChecksums(intercepted, "test-owner", "test-repo", release)
                }
            }, { event ->
                event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED &&
                    event.packageName?.toString() == context.packageName &&
                    event.text.any { it.toString() == message }
            }, 15_000)
            assertTrue(toast.text.any { it.toString() == message })
        } finally {
            instrumentation.runOnMainSync {
                context.stopService(Intent(context, UploadService::class.java))
                AppData.INSTANCE.authUser = previous
                activity.finishAndRemoveTask()
            }
        }
    }
}
