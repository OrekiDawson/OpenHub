package com.thirtydegreesray.openhub.translation

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.provider.Browser
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inspector.WindowInspector
import android.widget.TextView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thirtydegreesray.openhub.AppData
import com.thirtydegreesray.openhub.dao.AuthUser
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.mvp.model.Issue
import com.thirtydegreesray.openhub.mvp.model.Release
import com.thirtydegreesray.openhub.mvp.model.User
import com.thirtydegreesray.openhub.ui.activity.AboutActivity
import com.thirtydegreesray.openhub.ui.activity.IssueDetailActivity
import com.thirtydegreesray.openhub.ui.activity.ReleaseInfoActivity
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withTimeout
import androidx.preference.PreferenceManager
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.android.material.tabs.TabLayout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class TranslationSettingsDialogTest {
    @Test
    fun README使用页面生命周期关闭发送确认() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val previous = AppData.INSTANCE.loggedUser
        val previousAuth = AppData.INSTANCE.authUser
        val user = User().apply { id = "test-${UUID.randomUUID()}"; login = "translation-test" }
        val activity = instrumentation.startActivitySync(
            Intent(context, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as AboutActivity
        val page = object : androidx.lifecycle.LifecycleOwner {
            val registry = androidx.lifecycle.LifecycleRegistry(this)
            override val lifecycle: androidx.lifecycle.Lifecycle get() = registry
        }
        try {
            instrumentation.runOnMainSync {
                AppData.INSTANCE.authUser = AuthUser().apply { loginId = "translation-test" }
                AppData.INSTANCE.loggedUser = user
                page.registry.currentState = androidx.lifecycle.Lifecycle.State.STARTED
                MarkdownTranslationDialog.show(activity, page, "readme/owner/repo/main", { true }) { "# Installation" }
            }
            click(requireNotNull(waitForText(activity.getString(R.string.translation_google_web_engine))))
            assertNotNull(waitForText(activity.getString(R.string.translation_readme_google_confirmation)))
            instrumentation.runOnMainSync { page.registry.currentState = androidx.lifecycle.Lifecycle.State.DESTROYED }
            waitUntil {
                instrumentation.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(
                    activity.getString(R.string.translation_readme_google_confirmation),
                ).orEmpty().isEmpty()
            }
        } finally {
            instrumentation.runOnMainSync {
                page.registry.currentState = androidx.lifecycle.Lifecycle.State.DESTROYED
                AppData.INSTANCE.loggedUser = previous
                AppData.INSTANCE.authUser = previousAuth
                activity.finish()
            }
        }
    }

    @Test
    fun 发行详情从原始说明打开翻译确认() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val original = AppData.INSTANCE.loggedUser
        val originalAuth = AppData.INSTANCE.authUser
        val release = Release().apply {
            id = "1"
            tagName = "v1.0"
            body = "# Release notes\n\nRead the [guide](https://example.com/guide)."
        }
        val intent = Intent(instrumentation.targetContext, ReleaseInfoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("owner", "example")
            .putExtra("repoName", "release-notes-test")
            .putExtra("release", release)
        instrumentation.runOnMainSync {
            AppData.INSTANCE.authUser = AuthUser().apply { loginId = "translation-test" }
            AppData.INSTANCE.loggedUser = User().apply {
                id = "test-${UUID.randomUUID()}"
                login = "translation-test"
            }
        }
        var activity: android.app.Activity? = null
        try {
            val releaseActivity = instrumentation.startActivitySync(intent)
            activity = releaseActivity
            instrumentation.runOnMainSync {
                val translate = releaseActivity.findViewById<android.view.View>(R.id.translate_release_notes)
                assertTrue(translate.isShown)
                assertTrue(translate.performClick())
            }
            click(requireNotNull(waitForText(releaseActivity.getString(R.string.translation_google_web_engine))))
            assertNotNull(waitForText(releaseActivity.getString(R.string.translation_release_google_confirmation)))
            click(requireNotNull(waitForText(releaseActivity.getString(R.string.cancel))))
        } finally {
            instrumentation.runOnMainSync {
                AppData.INSTANCE.loggedUser = original
                AppData.INSTANCE.authUser = originalAuth
                activity?.finish()
            }
        }
    }

    @Test
    fun Issue正文菜单打开在线发送确认() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val original = AppData.INSTANCE.loggedUser
        val originalAuth = AppData.INSTANCE.authUser
        val user = User().apply {
            id = "test-${UUID.randomUUID()}"
            login = "translation-test"
        }
        val issue = Issue().apply {
            id = "1"
            number = 1
            title = "Translation fixture"
            state = Issue.IssueState.open
            repoUrl = "https://api.github.com/repos/example/translation-test"
            htmlUrl = "https://github.com/example/translation-test/issues/1"
            body = "Read the [guide](https://example.com/guide)."
            bodyHtml = "<p>Read the guide.</p>"
            setUser(user)
        }
        val intent = Intent(instrumentation.targetContext, IssueDetailActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("issue", issue)
        instrumentation.runOnMainSync {
            AppData.INSTANCE.authUser = AuthUser().apply { loginId = "translation-test" }
            AppData.INSTANCE.loggedUser = user
        }
        var activity: IssueDetailActivity? = null
        try {
            val detail = instrumentation.startActivitySync(intent) as IssueDetailActivity
            activity = detail
            instrumentation.runOnMainSync {
                assertTrue(detail.findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar).showOverflowMenu())
            }
            click(requireNotNull(waitForText(detail.getString(R.string.translation_translate_description_body))))
            click(requireNotNull(waitForText(detail.getString(R.string.translation_google_web_engine))))
            assertNotNull(waitForText(detail.getString(R.string.translation_description_google_confirmation)))
            click(requireNotNull(waitForText(detail.getString(R.string.cancel))))
        } finally {
            instrumentation.runOnMainSync {
                AppData.INSTANCE.loggedUser = original
                AppData.INSTANCE.authUser = originalAuth
                activity?.finish()
            }
        }
    }

    @Test
    fun 免费在线翻译显示隐私确认() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val previous = AppData.INSTANCE.loggedUser
        val previousAuth = AppData.INSTANCE.authUser
        val user = User().apply { id = "test-${UUID.randomUUID()}"; login = "translation-test" }
        val activity = instrumentation.startActivitySync(Intent(context, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            instrumentation.runOnMainSync {
                AppData.INSTANCE.authUser = AuthUser().apply { loginId = "translation-test" }
                AppData.INSTANCE.loggedUser = user
                RepositoryDescriptionTranslation.show(activity, "owner/repo", "hello") { true }
            }
            click(requireNotNull(waitForText(activity.getString(R.string.translation_google_web_engine))))
            assertNotNull(waitForText(activity.getString(R.string.translation_google_web_confirmation)))
            click(requireNotNull(waitForText(activity.getString(R.string.cancel))))
        } finally {
            instrumentation.runOnMainSync { AppData.INSTANCE.loggedUser = previous; AppData.INSTANCE.authUser = previousAuth; activity.finish() }
        }
    }

    @Test
    fun 离线模型可在设置中删除并按网络设置恢复() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val preferences = PreferenceManager.getDefaultSharedPreferences(context)
        val hadSetting = preferences.contains(OfflineTranslation.WIFI_ONLY)
        val originalWifi = preferences.getBoolean(OfflineTranslation.WIFI_ONLY, true)
        val manager = RemoteModelManager.getInstance()
        val model = TranslateRemoteModel.Builder("es").build()
        val wasDownloaded = manager.isModelDownloaded(model).awaitMlKit()
        val activity = instrumentation.startActivitySync(Intent(context, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            preferences.edit().putBoolean(OfflineTranslation.WIFI_ONLY, true).commit()
            assertTrue(OfflineTranslation.downloadConditions(context).isWifiRequired)
            withTimeout(180_000) { manager.download(model, DownloadConditions.Builder().requireWifi().build()).awaitMlKit() }
            instrumentation.runOnMainSync { OfflineModelSettings.show(activity) }
            val name = java.util.Locale.forLanguageTag("es").getDisplayName(activity.resources.configuration.locales[0])
            click(requireNotNull(waitForText("$name (es) · ${activity.getString(R.string.translation_offline_downloaded)}")))
            assertNotNull(waitForText(activity.getString(R.string.translation_offline_delete_confirm, name)))
            click(requireNotNull(waitForText(activity.getString(R.string.translation_delete))))
            waitUntil { !runBlocking { manager.isModelDownloaded(model).awaitMlKit() } }
            preferences.edit().putBoolean(OfflineTranslation.WIFI_ONLY, false).commit()
            assertFalse(OfflineTranslation.downloadConditions(context).isWifiRequired)
        } finally {
            if (wasDownloaded) withTimeout(180_000) { manager.download(model, DownloadConditions.Builder().requireWifi().build()).awaitMlKit() }
            else manager.deleteDownloadedModel(model).awaitMlKit()
            val editor = preferences.edit()
            if (hadSetting) editor.putBoolean(OfflineTranslation.WIFI_ONLY, originalWifi) else editor.remove(OfflineTranslation.WIFI_ONLY)
            editor.commit()
            instrumentation.runOnMainSync { activity.finish() }
        }
        Unit
    }

    @Test
    fun 离线模型列表随宿主销毁关闭() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.targetContext, AboutActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK),
        ) as AboutActivity
        var modelWindow: View? = null
        val attachedAtDestroy = java.util.concurrent.atomic.AtomicReference<Boolean>()
        val observer = object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                attachedAtDestroy.set(modelWindow?.isAttachedToWindow)
            }
        }
        try {
            instrumentation.runOnMainSync {
                // 先注册，以便在对话框的销毁回调之后、系统兜底移除窗口之前检查。
                activity.lifecycle.addObserver(observer)
                OfflineModelSettings.show(activity)
            }
            val title = activity.getString(R.string.translation_offline_models) + "\n"
            waitUntil {
                instrumentation.runOnMainSync {
                    modelWindow = WindowInspector.getGlobalWindowViews().firstOrNull {
                        it.isAttachedToWindow &&
                            it.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)
                                ?.text?.startsWith(title) == true
                    }
                }
                modelWindow != null
            }
            instrumentation.runOnMainSync { activity.finishAndRemoveTask() }
            waitUntil { attachedAtDestroy.get() != null }
            assertEquals("宿主销毁时应主动关闭离线模型列表", false, attachedAtDestroy.get())
        } finally {
            instrumentation.runOnMainSync {
                activity.lifecycle.removeObserver(observer)
                if (!activity.isFinishing) activity.finishAndRemoveTask()
            }
        }
    }

    @Test
    fun 未配置供应商时仍可选择端侧翻译() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val previous = AppData.INSTANCE.loggedUser
        val previousAuth = AppData.INSTANCE.authUser
        val user = User().apply { id = "test-${UUID.randomUUID()}"; login = "translation-test" }
        val activity = instrumentation.startActivitySync(Intent(context, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            instrumentation.runOnMainSync {
                AppData.INSTANCE.authUser = AuthUser().apply { loginId = "translation-test" }; AppData.INSTANCE.loggedUser = user
                RepositoryDescriptionTranslation.show(activity, "owner/repo", "hello") { true }
            }
            val engineLabel = activity.getString(R.string.translation_offline_engine)
            waitUntil {
                val root = instrumentation.uiAutomation.rootInActiveWindow
                val option = root?.findAccessibilityNodeInfosByText(engineLabel)
                    ?.firstOrNull { it.text?.toString() == engineLabel && it.isVisibleToUser }
                clickIfAvailable(option)
            }
            assertNotNull(waitForText(activity.getString(R.string.translation_offline_confirmation)))
            click(requireNotNull(waitForText(activity.getString(R.string.cancel))))
        } finally {
            instrumentation.runOnMainSync { AppData.INSTANCE.loggedUser = previous; AppData.INSTANCE.authUser = previousAuth; activity.finish() }
        }
    }

    @Test
    fun 仓库内容更新后不发送旧简介() = assertBlockedAfterConfirmation { isCurrent -> isCurrent.set(false) }

    @Test
    fun 认证账号切换时不发送旧账号内容() = assertBlockedAfterConfirmation {
        InstrumentationRegistry.getInstrumentation().runOnMainSync { AppData.INSTANCE.authUser = null }
    }

    private fun assertBlockedAfterConfirmation(invalidate: (AtomicBoolean) -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val original = AppData.INSTANCE.loggedUser
        val originalAuth = AppData.INSTANCE.authUser
        val owner = "test-${UUID.randomUUID()}"
        val user = User().apply { id = owner; login = "translation-test" }
        val store = AndroidTranslationAccountStore(context)
        val isCurrent = AtomicBoolean(true)
        val server = ServerSocket(0).apply { soTimeout = 1_000 }
        val id = UUID.randomUUID().toString()
        val account = TranslationAccount(id, owner, "custom", "custom", "http://127.0.0.1:${server.localPort}/v1",
            "test-model", TranslationProtocol.OPENAI_CHAT_COMPLETIONS, "", 0, allowLocalHttp = true)
        val activity = instrumentation.startActivitySync(Intent(context, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            val saved = store.save(account, "test-key".toCharArray())
            instrumentation.runOnMainSync {
                AppData.INSTANCE.authUser = AuthUser().apply { loginId = "translation-test" }; AppData.INSTANCE.loggedUser = user
                RepositoryDescriptionTranslation.show(activity, "owner/repo", "hello") { isCurrent.get() }
            }
            click(requireNotNull(waitForText("${TranslationProviderRegistry.find(saved.providerId)!!.brandName} · test-model\n${account.baseUrl}")))
            waitForText(activity.getString(R.string.translation_confirm_title))
            invalidate(isCurrent)
            click(requireNotNull(waitForText(activity.getString(R.string.translation_send))))
            org.junit.Assert.assertThrows(java.net.SocketTimeoutException::class.java) { server.accept() }
        } finally {
            server.close()
            store.delete(owner, id)
            instrumentation.runOnMainSync { AppData.INSTANCE.loggedUser = original; AppData.INSTANCE.authUser = originalAuth; activity.finish() }
        }
    }

    @Test
    fun 仓库简介发送前确认并显示原文与译文() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val original = AppData.INSTANCE.loggedUser
        val originalAuth = AppData.INSTANCE.authUser
        val owner = "test-${UUID.randomUUID()}"
        val user = User().apply { id = owner; login = "translation-test" }
        val store = AndroidTranslationAccountStore(context)
        val requests = AtomicInteger()
        val server = ServerSocket(0)
        val worker = thread {
            try { while (!server.isClosed) server.accept().use { socket ->
                socket.soTimeout = 10_000
                val input = socket.getInputStream().bufferedReader(Charsets.UTF_8)
                var length = 0
                while (true) {
                    val line = input.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Content-Length:", true)) length = line.substringAfter(':').trim().toInt()
                }
                val body = CharArray(length)
                var read = 0
                while (read < length) {
                    val count = input.read(body, read, length - read)
                    if (count < 0) break
                    read += count
                }
                val attempt = requests.incrementAndGet()
                val usage = if (attempt == 1) ""","usage":{"prompt_tokens":12,"completion_tokens":5,"total_tokens":17}""" else ""
                val response = """{"id":"test","object":"chat.completion","created":0,"model":"test-model","choices":[{"index":0,"message":{"role":"assistant","content":"测试译文 $attempt"},"finish_reason":"stop"}]$usage}""".toByteArray(Charsets.UTF_8)
                socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${response.size}\r\nConnection: close\r\n\r\n".toByteArray())
                socket.getOutputStream().write(response)
            } } catch (_: java.net.SocketException) { }
        }
        val id = UUID.randomUUID().toString()
        val account = TranslationAccount(id, owner, "custom", "custom", "http://127.0.0.1:${server.localPort}/v1",
            "test-model", TranslationProtocol.OPENAI_CHAT_COMPLETIONS, "", 0, allowLocalHttp = true)
        val activity = instrumentation.startActivitySync(Intent(context, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            val saved = store.save(account, "test-key".toCharArray())
            instrumentation.runOnMainSync { AppData.INSTANCE.authUser = AuthUser().apply { loginId = "translation-test" }; AppData.INSTANCE.loggedUser = user; RepositoryDescriptionTranslation.show(activity, "owner/repo", "hello") { true } }
            val label = "${TranslationProviderRegistry.find(saved.providerId)!!.brandName} · test-model\n${account.baseUrl}"
            for (attempt in 1..2) {
                waitUntil { clickIfAvailable(waitForText(label)) }
                waitForText(activity.getString(R.string.translation_confirm_title))
                assertEquals(attempt - 1, requests.get())
                waitUntil { clickIfAvailable(waitForText(activity.getString(R.string.translation_send))) }
                waitForText("hello")
                waitForText("测试译文 $attempt")
                val unknown = activity.getString(R.string.translation_usage_unknown)
                val usageText = if (attempt == 1) activity.getString(R.string.translation_usage_reported, "12", "5")
                    else activity.getString(R.string.translation_usage_reported, unknown, unknown)
                assertNotNull(waitForText(usageText))
                assertEquals(attempt, requests.get())
                if (attempt == 1) {
                    waitUntil { clickIfAvailable(waitForText(activity.getString(R.string.translation_retry))) }
                    waitForText(activity.getString(R.string.translation_offline_engine))
                    waitForText(activity.getString(R.string.translation_google_web_engine))
                }
            }
            waitUntil { clickIfAvailable(waitForText(activity.getString(R.string.translation_retry))) }
            waitUntil { clickIfAvailable(waitForText(activity.getString(R.string.translation_offline_engine))) }
            waitForText(activity.getString(R.string.translation_offline_confirmation))
            click(requireNotNull(waitForText(activity.getString(R.string.cancel))))
            waitForText("测试译文 2")
            assertEquals(2, requests.get())
        } finally {
            server.close()
            worker.join(2_000)
            store.delete(owner, id)
            instrumentation.runOnMainSync { AppData.INSTANCE.loggedUser = original; AppData.INSTANCE.authUser = originalAuth; activity.finish() }
        }
    }

    @Test
    fun 翻译预览可切换三种模式() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val activity = instrumentation.startActivitySync(
            Intent(context, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as AboutActivity
        lateinit var dialog: androidx.appcompat.app.AlertDialog
        var observersBefore = 0
        var dismissals = 0
        try {
            instrumentation.runOnMainSync {
                observersBefore = (activity.lifecycle as androidx.lifecycle.LifecycleRegistry).observerCount
                dialog = TranslationPreview.create(activity, "Original diagnostic", "翻译测试内容") { dismissals++ }
                dialog.show()
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                val modes = requireNotNull(dialog.findViewById<TabLayout>(R.id.translation_preview_modes))
                val original = requireNotNull(dialog.findViewById<TextView>(R.id.translation_preview_original))
                val translation = requireNotNull(dialog.findViewById<TextView>(R.id.translation_preview_translated))
                assertTrue(modes.isShown && modes.height > 0)
                assertEquals(1, modes.selectedTabPosition)
                assertFalse(original.isShown)
                assertTrue(translation.isShown)

                val tabs = modes.getChildAt(0) as ViewGroup
                assertTrue(tabs.getChildAt(0).performClick())
                assertEquals(0, modes.selectedTabPosition)
                assertTrue(original.isShown)
                assertFalse(translation.isShown)

                assertTrue(tabs.getChildAt(2).performClick())
                assertEquals(2, modes.selectedTabPosition)
                assertTrue(original.isShown)
                assertTrue(translation.isShown)
                assertEquals("Original diagnostic", original.text.toString())
                assertEquals("翻译测试内容", translation.text.toString())
                assertEquals(observersBefore + 1, (activity.lifecycle as androidx.lifecycle.LifecycleRegistry).observerCount)
                dialog.dismiss()
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertEquals(observersBefore, (activity.lifecycle as androidx.lifecycle.LifecycleRegistry).observerCount)
                assertEquals(1, dismissals)
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    @Test
    fun 模型选择支持搜索并保留实际模型ID() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val activity = instrumentation.startActivitySync(
            Intent(context, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        var selected: TranslationModelOption? = null
        try {
            val choices = listOf(
                TranslationModelOption("alpha-1", "provider", "region", displayName = "Alpha", supportsTextTranslation = true),
                TranslationModelOption("beta-2", "provider", "region", displayName = "Beta"),
                TranslationModelOption("gamma-3", "provider", "region", displayName = "Gamma", supportsTextTranslation = false),
            )
            var favorites = emptySet<String>()
            instrumentation.runOnMainSync {
                TranslationSettingsDialog.showModels(activity, choices, favorites, { id, favorite ->
                    favorites = if (favorite) favorites + id else favorites - id
                    favorites
                }) { option -> selected = option }
            }
            waitUntil { editFields().size == 1 }
            assertNotNull(waitForText(activity.getString(R.string.translation_model_text_unknown)))
            assertNotNull(waitForText(activity.getString(R.string.translation_model_text_unsupported)))
            setText(editFields().single(), "BETA")
            val textFilterLabel = activity.getString(R.string.translation_models_text_only)
            click(requireNotNull(waitForText(textFilterLabel)))
            waitForText(activity.getString(R.string.translation_models_no_match))
            click(requireNotNull(waitForText(textFilterLabel)))
            val label = "Beta · beta-2"
            val favorite = activity.getString(R.string.translation_model_favorite, label)
            waitUntil {
                val root = instrumentation.uiAutomation.rootInActiveWindow
                root?.findAccessibilityNodeInfosByText(favorite)?.any {
                    it.contentDescription?.toString() == favorite && clickIfAvailable(it)
                } == true
            }
            val favoritesOnly = activity.getString(R.string.translation_models_favorites_only)
            click(requireNotNull(waitForText(favoritesOnly)))
            setText(editFields().single(), "")
            waitForText(label)
            click(requireNotNull(waitForText(label)))
            waitUntil { selected != null }
            assertEquals("beta-2", selected?.id)
            assertEquals(setOf("beta-2"), favorites)
            val allowWrite = CompletableDeferred<Unit>()
            val saved = CompletableDeferred<Set<String>>()
            instrumentation.runOnMainSync {
                selected = null
                TranslationSettingsDialog.showModels(activity, choices, favorites, { id, _ ->
                    allowWrite.await()
                    (favorites + id).also { saved.complete(it) }
                }) { option -> selected = option }
            }
            val alpha = "Alpha · alpha-1"
            val alphaFavorite = activity.getString(R.string.translation_model_favorite, alpha)
            waitUntil {
                instrumentation.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(alphaFavorite)?.any {
                    it.contentDescription?.toString() == alphaFavorite && clickIfAvailable(it)
                } == true
            }
            click(requireNotNull(waitForText(alpha)))
            waitUntil { selected?.id == "alpha-1" }
            instrumentation.waitForIdleSync()
            allowWrite.complete(Unit)
            assertEquals(setOf("alpha-1", "beta-2"), runBlocking { withTimeout(5_000) { saved.await() } })
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    @Test
    fun 关闭发起刷新的页面后另一页面仍显示模型() =
        verifyModelRefreshAfterClose(editEndpoint = false)

    @Test
    fun 修改未保存的端点后不会接手续刷() =
        verifyModelRefreshAfterClose(editEndpoint = true)

    private fun verifyModelRefreshAfterClose(editEndpoint: Boolean) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val app = AppData.INSTANCE
        val previousUser = app.loggedUser
        val previousAuth = app.authUser
        val owner = "refresh-test-${UUID.randomUUID()}"
        val store = AndroidTranslationAccountStore(context)
        val account = store.save(TranslationAccount(UUID.randomUUID().toString(), owner, "custom", "custom",
            "https://example.com/v1", "test-model", TranslationProtocol.OPENAI_CHAT_COMPLETIONS, "", 0),
            "fixture-key".toCharArray())
        val field = TranslationSettingsDialog::class.java.getDeclaredField("catalog").apply { isAccessible = true }
        val previousCatalog = field.get(TranslationSettingsDialog)
        val keyReads = AtomicInteger()
        val requests = AtomicInteger()
        val discovery = object : TranslationModelDiscovery {
            override suspend fun discover(account: TranslationAccount, apiKey: CharArray): List<TranslationModelOption> {
                if (requests.incrementAndGet() == 1) awaitCancellation()
                return listOf(TranslationModelOption("refreshed-model", account.providerId, account.serviceRegionId,
                    supportsTextTranslation = true))
            }
        }
        val catalog = CachedTranslationModelCatalog(
            TranslationSecretStore { keyReads.incrementAndGet(); "fixture-key".toCharArray() },
            discovery, metadataSource = TranslationModelMetadataSource { _, _ -> emptyMap() },
        )
        val activities = mutableListOf<Activity>()
        fun startRefresh(): Activity {
            val activity = instrumentation.startActivitySync(Intent(context, AboutActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK))
            activities += activity
            instrumentation.runOnMainSync { TranslationSettingsDialog.show(activity) }
            val preset = requireNotNull(TranslationProviderRegistry.find(account.providerId))
            val region = preset.regions.firstOrNull { it.id == account.serviceRegionId }?.nativeName
                ?: account.serviceRegionId
            val label = "${preset.brandName} · $region · ${account.modelName}\n${account.baseUrl}"
            click(requireNotNull(waitForText(label)))
            click(requireNotNull(waitForText(activity.getString(R.string.translation_models_load))))
            return activity
        }
        try {
            instrumentation.runOnMainSync {
                app.authUser = AuthUser().apply { loginId = "refresh-test" }
                app.loggedUser = User().apply { login = "refresh-test"; id = owner }
                field.set(TranslationSettingsDialog, catalog)
            }
            val first = startRefresh()
            waitUntil { requests.get() == 1 }
            val second = startRefresh()
            waitUntil { keyReads.get() == 3 }
            if (editEndpoint) setText(editFields().first(), "https://example.com/different/v1")
            instrumentation.runOnMainSync { first.finishAndRemoveTask() }
            if (editEndpoint) {
                assertNotNull(waitForText(second.getString(R.string.translation_models_save_first)))
            } else {
                click(requireNotNull(waitForText("refreshed-model")))
                waitUntil { editFields().any { it.text?.toString() == "refreshed-model" } }
            }
            assertTrue(requireNotNull(waitForText(second.getString(R.string.translation_models_load))).isEnabled)
            assertEquals(if (editEndpoint) 1 else 2, requests.get())
        } finally {
            instrumentation.runOnMainSync {
                activities.forEach { it.finishAndRemoveTask() }
                field.set(TranslationSettingsDialog, previousCatalog)
                app.loggedUser = previousUser
                app.authUser = previousAuth
            }
            store.delete(owner, account.id)
        }
    }

    @Test
    fun KimiArena预设可选择并保存自定义地址和模型() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val original = AppData.INSTANCE.loggedUser
        val originalAuth = AppData.INSTANCE.authUser
        val owner = "test-${UUID.randomUUID()}"
        val store = AndroidTranslationAccountStore(context)
        val activity = instrumentation.startActivitySync(
            Intent(context, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        try {
            instrumentation.runOnMainSync {
                AppData.INSTANCE.authUser = AuthUser().apply { loginId = "translation-test" }
                AppData.INSTANCE.loggedUser = User().apply { id = owner; login = "translation-test" }
                TranslationSettingsDialog.show(activity)
            }
            click(requireNotNull(waitForText(activity.getString(R.string.translation_add_account))))
            click(requireNotNull(waitForText(activity.getString(R.string.translation_category_official))))
            click(requireNotNull(waitForText(activity.getString(R.string.translation_category_aggregator))))
            val firstAggregator = TranslationProviderRegistry.providers.first {
                it.category == TranslationProviderCategory.AGGREGATOR
            }
            click(requireNotNull(waitForText(firstAggregator.brandName)))
            click(requireNotNull(waitForText("kimi的赛车小铺")))
            waitUntil { editFields().firstOrNull()?.text?.toString() == "https://kimiarena.com" }
            assertNotNull(waitForText("OpenAI Responses"))
            assertNotNull(waitForText(activity.getString(R.string.translation_provider_billing)))
            assertTrue(store.list(owner).isEmpty())
            setText(editFields()[0], "https://example.com/compatible")
            setText(editFields()[1], "test-model")
            setText(editFields()[2], "test-key")
            val openedLink = java.util.concurrent.atomic.AtomicReference<Intent>()
            val monitor = object : Instrumentation.ActivityMonitor() {
                @Suppress("DEPRECATION")
                override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                    val target = if (intent.action == Intent.ACTION_CHOOSER) {
                        intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return null
                    } else intent
                    if (target.action != Intent.ACTION_VIEW || target.data?.scheme != "https") return null
                    openedLink.set(target)
                    return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
                }
            }
            instrumentation.addMonitor(monitor)
            try {
                fun assertPublicLink(action: Int, expected: String) {
                    openedLink.set(null)
                    click(requireNotNull(waitForText(activity.getString(action))))
                    waitUntil { openedLink.get() != null }
                    val intent = requireNotNull(openedLink.get())
                    assertEquals(expected, intent.dataString)
                    assertTrue(intent.clipData == null)
                    assertTrue(intent.extras?.keySet().orEmpty().none { it.contains("Authorization", true) })
                    assertFalse(intent.toUri(Intent.URI_INTENT_SCHEME).contains("test-key"))
                    val headers = intent.getBundleExtra(Browser.EXTRA_HEADERS)
                    assertTrue(headers?.keySet().orEmpty().none { name ->
                        name.equals("Authorization", ignoreCase = true) || name.contains("test-key") ||
                            headers?.getCharSequence(name)?.contains("test-key") == true
                    })
                    assertTrue(store.list(owner).isEmpty())
                }
                assertPublicLink(R.string.translation_provider_website, "https://kimiarena.com/")
                assertPublicLink(R.string.translation_provider_billing, "https://kimiarena.com/key-usage")
            } finally {
                instrumentation.removeMonitor(monitor)
            }
            click(requireNotNull(waitForText(activity.getString(R.string.translation_category_aggregator))))
            click(requireNotNull(waitForText(activity.getString(R.string.translation_category_official))))
            assertNotNull(waitForText(activity.getString(R.string.translation_discard_entered_key)))
            click(requireNotNull(waitForText(activity.getString(R.string.cancel))))
            click(requireNotNull(waitForText(activity.getString(R.string.translation_save))))
            waitUntil { store.list(owner).size == 1 }
            val account = store.list(owner).single()
            assertEquals("kimiarena", account.providerId)
            assertEquals("https://example.com/compatible", account.baseUrl)
            assertEquals("test-model", account.modelName)
            assertEquals(TranslationProtocol.OPENAI_RESPONSES, account.protocol)
        } finally {
            store.list(owner).forEach { store.delete(owner, it.id) }
            instrumentation.runOnMainSync {
                AppData.INSTANCE.loggedUser = original
                AppData.INSTANCE.authUser = originalAuth
                activity.finish()
            }
        }
    }

    @Test
    fun 官方Gemini预设保存自定义地址和请求限额() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val original = AppData.INSTANCE.loggedUser
        val originalAuth = AppData.INSTANCE.authUser
        val owner = "gemini-test-${UUID.randomUUID()}"
        val store = AndroidTranslationAccountStore(context)
        val activity = instrumentation.startActivitySync(
            Intent(context, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        try {
            instrumentation.runOnMainSync {
                AppData.INSTANCE.authUser = AuthUser().apply { loginId = "gemini-test" }
                AppData.INSTANCE.loggedUser = User().apply { id = owner; login = "gemini-test" }
                TranslationSettingsDialog.show(activity)
            }
            click(requireNotNull(waitForText(activity.getString(R.string.translation_add_account))))
            click(requireNotNull(waitForText("OpenAI")))
            click(requireNotNull(waitForText("Google Gemini")))
            waitUntil { editFields().firstOrNull()?.text?.toString() == "https://generativelanguage.googleapis.com" }
            assertNotNull(waitForText("Gemini API"))
            assertTrue(store.list(owner).isEmpty())
            setText(editFields()[0], "https://example.com/gemini/v1beta")
            setText(editFields()[1], "models/test-gemini")
            setText(editFields()[2], "test-key")
            click(requireNotNull(waitForText(activity.getString(R.string.translation_request_limits))))
            waitUntil { editFields().size == 6 }
            setText(editFields()[3], "45")
            setText(editFields()[4], "2")
            setText(editFields()[5], "800")
            click(requireNotNull(waitForText(activity.getString(R.string.translation_save))))
            waitUntil { store.list(owner).size == 1 }
            val saved = store.list(owner).single()
            assertEquals("google-gemini", saved.providerId)
            assertEquals(TranslationProtocol.GEMINI_NATIVE, saved.protocol)
            assertEquals("https://example.com/gemini/v1beta", saved.baseUrl)
            assertEquals("models/test-gemini", saved.modelName)
            assertEquals(TranslationLimits(timeoutSeconds = 45, concurrency = 2, maxOutputTokens = 800), saved.limits)
        } finally {
            store.list(owner).forEach { store.delete(owner, it.id) }
            instrumentation.runOnMainSync {
                AppData.INSTANCE.loggedUser = original
                AppData.INSTANCE.authUser = originalAuth
                activity.finish()
            }
        }
    }

    @Test
    fun 补齐Groq官方预设后已保存的自定义账号仍可编辑() =
        verifyCloudPresetKeepsManualAccount("groq", "Groq", "https://api.groq.com/openai/v1")

    @Test
    fun SambaCloud预设与已保存的手工配置并存() =
        verifyCloudPresetKeepsManualAccount("sambanova", "SambaNova", "https://api.sambanova.ai/v1")

    private fun verifyCloudPresetKeepsManualAccount(providerId: String, brand: String, baseUrl: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val previousUser = AppData.INSTANCE.loggedUser
        val previousAuth = AppData.INSTANCE.authUser
        val owner = "cloud-preset-test-${UUID.randomUUID()}"
        val login = "cloud-preset-test"
        val store = AndroidTranslationAccountStore(context)
        val legacy = store.save(TranslationAccount(UUID.randomUUID().toString(), owner, providerId, "custom-endpoint",
            "https://example.com/legacy/v1", "existing-model", TranslationProtocol.OPENAI_RESPONSES, "", 0),
            "test-key".toCharArray())
        val activity = instrumentation.startActivitySync(
            Intent(context, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        try {
            instrumentation.runOnMainSync {
                AppData.INSTANCE.authUser = AuthUser().apply { loginId = login }
                AppData.INSTANCE.loggedUser = User().apply { id = owner; this.login = login }
                TranslationSettingsDialog.show(activity)
            }
            click(requireNotNull(waitForText("$brand · 自定义服务区域 · existing-model\nhttps://example.com/legacy/v1")))
            waitUntil { editFields().firstOrNull()?.text?.toString() == legacy.baseUrl }
            assertNotNull(waitForText("OpenAI Responses"))
            assertEquals(legacy.modelName, editFields()[1].text?.toString())
            setText(editFields()[1], "edited-model")
            click(requireNotNull(waitForText(activity.getString(R.string.translation_save))))
            waitUntil { store.list(owner).single().modelName == "edited-model" }
            val edited = store.list(owner).single()
            assertEquals(legacy.copy(configVersion = edited.configVersion, modelName = "edited-model"), edited)

            click(requireNotNull(waitForText("$brand · 自定义服务区域 · edited-model\nhttps://example.com/legacy/v1")))
            click(requireNotNull(waitForText("自定义服务区域")))
            click(requireNotNull(waitForText("Global")))
            waitUntil { editFields().firstOrNull()?.text?.toString() == baseUrl }
            assertNotNull(waitForText("OpenAI Chat Completions"))
            assertNotNull(waitForText(activity.getString(R.string.translation_provider_website)))
            assertNotNull(waitForText(activity.getString(R.string.translation_provider_docs)))
            assertNotNull(waitForText(activity.getString(R.string.translation_provider_api_key_page)))
            click(requireNotNull(waitForText(activity.getString(R.string.cancel))))
            assertEquals(listOf(edited), store.list(owner))
        } finally {
            store.list(owner).forEach { store.delete(owner, it.id) }
            instrumentation.runOnMainSync {
                AppData.INSTANCE.loggedUser = previousUser
                AppData.INSTANCE.authUser = previousAuth
                activity.finish()
            }
        }
    }

    @Test
    fun 设置界面保存当前账号的供应商配置() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val original = AppData.INSTANCE.loggedUser
        val originalAuth = AppData.INSTANCE.authUser
        val owner = "test-${UUID.randomUUID()}"
        val user = User().apply { id = owner; login = "translation-test" }
        val store = AndroidTranslationAccountStore(context)
        val activity = instrumentation.startActivitySync(
            Intent(context, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        try {
            instrumentation.runOnMainSync {
                AppData.INSTANCE.authUser = AuthUser().apply { loginId = "translation-test" }; AppData.INSTANCE.loggedUser = user
                TranslationSettingsDialog.show(activity)
            }
            val add = waitForText(activity.getString(R.string.translation_add_account))
            assertNotNull(add)
            click(requireNotNull(add))
            waitUntil { editFields().size == 3 }
            setText(editFields()[0], "https://example.com/v1")
            setText(editFields()[1], "test-model")
            setText(editFields()[2], "test-key")
            click(requireNotNull(waitForText(activity.getString(R.string.translation_request_limits))))
            waitUntil { editFields().size == 6 }
            setText(editFields()[3], "45")
            setText(editFields()[4], "3")
            setText(editFields()[5], "800")
            click(requireNotNull(waitForText(activity.getString(R.string.translation_save))))
            waitUntil { store.list(owner).isNotEmpty() }
            val account = store.list(owner).single()
            assertEquals(TranslationLimits(timeoutSeconds = 45, concurrency = 3, maxOutputTokens = 800), account.limits)
            assertEquals("test-model", account.modelName)
            assertEquals("https://example.com/v1", account.baseUrl)
            assertArrayEquals("test-key".toCharArray(), AndroidTranslationSecretStore(context).getApiKey(account.secretRef))
            val preset = TranslationProviderRegistry.find(account.providerId)!!
            val region = preset.regions.firstOrNull { it.id == account.serviceRegionId }?.nativeName ?: account.serviceRegionId
            click(requireNotNull(waitForText("${preset.brandName} · $region · test-model\n${account.baseUrl}")))
            waitUntil { editFields().size == 3 }
            setText(editFields()[0], "https://changed.example/v1")
            click(requireNotNull(waitForText(activity.getString(R.string.translation_models_load))))
            SystemClock.sleep(300)
            assertEquals(account, store.list(owner).single())
            setText(editFields()[0], "https://example.com/v1")
            setText(editFields()[0], "https://other.example/v1")
            click(requireNotNull(waitForText(activity.getString(R.string.translation_save))))
            assertEquals("https://example.com/v1", store.list(owner).single().baseUrl)
            setText(editFields()[0], "https://example.com/v1")
            setText(editFields()[1], "edited-model")
            click(requireNotNull(waitForText(activity.getString(R.string.translation_save))))
            waitUntil { store.list(owner).single().configVersion == 2L }
            assertEquals(account.secretRef, store.list(owner).single().secretRef)
            click(requireNotNull(waitForText("${preset.brandName} · $region · edited-model\n${account.baseUrl}")))
            click(requireNotNull(waitForText(activity.getString(R.string.translation_delete))))
            val confirmation = requireNotNull(waitForText(activity.getString(R.string.translation_delete_confirm)))
            val root = requireNotNull(instrumentation.uiAutomation.windows.firstOrNull { it.id == confirmation.windowId }?.root)
            val label = activity.getString(R.string.translation_delete)
            val button = root.findAccessibilityNodeInfosByText(label)
                .first { it.isVisibleToUser && it.isClickable && it.text.toString().equals(label, ignoreCase = true) }
            click(button)
            waitUntil { store.list(owner).isEmpty() }
        } finally {
            store.list(owner).forEach { store.delete(owner, it.id) }
            instrumentation.runOnMainSync { AppData.INSTANCE.loggedUser = original; AppData.INSTANCE.authUser = originalAuth; activity.finish() }
        }
    }

    private fun waitForText(text: String): AccessibilityNodeInfo? {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.uiAutomation
        val info = automation.serviceInfo
        if (info.flags and AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS == 0) {
            info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            automation.serviceInfo = info
        }
        val packageName = instrumentation.targetContext.packageName
        var result: AccessibilityNodeInfo? = null
        waitUntil {
            result = automation.windows.asSequence().sortedByDescending { it.layer }.mapNotNull { it.root }
                .filter { it.packageName?.toString() == packageName }
                .flatMap { it.findAccessibilityNodeInfosByText(text).asSequence() }
                .firstOrNull { it.isVisibleToUser && it.text?.toString() == text }
            result != null
        }
        return result
    }

    private fun editFields(): List<AccessibilityNodeInfo> {
        val fields = mutableListOf<AccessibilityNodeInfo>()
        fun visit(node: AccessibilityNodeInfo?) {
            if (node == null) return
            if (node.className == "android.widget.EditText") fields.add(node)
            for (index in 0 until node.childCount) visit(node.getChild(index))
        }
        visit(InstrumentationRegistry.getInstrumentation().uiAutomation.rootInActiveWindow)
        return fields
    }

    private fun setText(node: AccessibilityNodeInfo, text: String) {
        val arguments = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        check(node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments))
    }

    private fun click(node: AccessibilityNodeInfo) {
        check(clickIfAvailable(node))
    }

    private fun clickIfAvailable(node: AccessibilityNodeInfo?): Boolean {
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isClickable) target = target.parent
        return target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 15_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return
            SystemClock.sleep(100)
        }
        error("等待翻译设置界面超时")
    }
}
