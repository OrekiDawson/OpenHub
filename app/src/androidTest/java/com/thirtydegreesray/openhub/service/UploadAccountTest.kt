package com.thirtydegreesray.openhub.service

import android.app.NotificationManager
import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.view.accessibility.AccessibilityEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thirtydegreesray.openhub.AppData
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.dao.AuthUser
import com.thirtydegreesray.openhub.mvp.model.Release
import com.thirtydegreesray.openhub.mvp.model.UploadItem
import com.thirtydegreesray.openhub.ui.activity.AboutActivity
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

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

    @Test
    fun 地址查询失败仅重试查询且下个文件使用迁移地址() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val previous = AppData.INSTANCE.authUser
        val notificationId = Int.MAX_VALUE - 417
        val source = File.createTempFile("upload-request", ".apk", context.cacheDir)
        val service = object : UploadService() {
            init { attachBaseContext(context) }
        }
        lateinit var queued: Intent
        val intercepted = object : ContextWrapper(context) {
            override fun startForegroundService(intent: Intent): ComponentName? {
                queued = intent
                return null
            }
        }
        val calls = mutableListOf<String>()
        var lookups = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val path = request.url.encodedPath
            calls += "${request.method} ${request.url.host}$path"
            val (code, body) = when (request.method to path) {
                "GET" to "/repos/test-owner/test-repo/releases/42" -> when (++lookups) {
                    1 -> 503 to """{"message":"暂时不可用"}"""
                    2 -> 200 to """{"upload_url":"https://uploads.github.com/repos/test-owner/test-repo/releases/42/assets{?name,label}"}"""
                    3 -> 200 to """{"upload_url":"https://uploads.github.com/repos/new-owner/test-repo/releases/42/assets{?name,label}"}"""
                    else -> error("意外的地址查询次数 $lookups")
                }
                "POST" to "/repos/test-owner/test-repo/releases/42/assets",
                "POST" to "/repos/new-owner/test-repo/releases/42/assets" -> {
                    assertNull(request.header("Expect"))
                    val buffer = Buffer()
                    requireNotNull(request.body).writeTo(buffer)
                    assertEquals("fixture", buffer.readUtf8())
                    201 to "{}"
                }
                else -> error("意外的请求 ${calls.last()}")
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(code).message("fixture").body(body.toResponseBody()).build()
        }.build()
        instrumentation.runOnMainSync { service.onCreate() }
        try {
            AppData.INSTANCE.authUser = AuthUser("synthetic-token").apply { loginId = "upload-test" }
            source.writeText("fixture")
            val items = arrayListOf("first.apk", "second.apk").mapTo(arrayListOf()) {
                UploadItem(Uri.fromFile(source).toString(), it, source.length())
            }
            val release = Release().apply { id = "42" }
            UploadService.start(intercepted, "test-owner", "test-repo", release, items, false, null)
            UploadService::class.java.getDeclaredField("client").apply { isAccessible = true }.set(service, client)
            val jobType = UploadService::class.java.declaredClasses.single { it.simpleName == "Job" }
            val job = jobType.getDeclaredMethod("from", Integer.TYPE, Intent::class.java)
                .apply { isAccessible = true }.invoke(null, notificationId, queued)
            val upload = UploadService::class.java.getDeclaredMethod("uploadWithRetry", jobType, UploadItem::class.java)
                .apply { isAccessible = true }
            items.forEach { upload.invoke(service, job, it) }
            assertEquals(listOf(
                "GET api.github.com/repos/test-owner/test-repo/releases/42",
                "GET api.github.com/repos/test-owner/test-repo/releases/42",
                "POST uploads.github.com/repos/test-owner/test-repo/releases/42/assets",
                "GET api.github.com/repos/test-owner/test-repo/releases/42",
                "POST uploads.github.com/repos/new-owner/test-repo/releases/42/assets",
            ), calls)
        } finally {
            instrumentation.runOnMainSync {
                service.onDestroy()
                context.getSystemService(NotificationManager::class.java)?.cancel(notificationId)
                AppData.INSTANCE.authUser = previous
            }
            source.delete()
        }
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
