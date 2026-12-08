package com.thirtydegreesray.openhub.translation

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thirtydegreesray.openhub.AppData
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.mvp.model.User
import com.thirtydegreesray.openhub.ui.activity.AboutActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class TranslationSettingsDialogTest {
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
                TranslationModelOption("alpha-1", "provider", "region", displayName = "Alpha"),
                TranslationModelOption("beta-2", "provider", "region", displayName = "Beta"),
            )
            val method = TranslationSettingsDialog::class.java.getDeclaredMethod(
                "showModels", android.app.Activity::class.java, List::class.java, kotlin.jvm.functions.Function1::class.java,
            ).apply { isAccessible = true }
            instrumentation.runOnMainSync {
                method.invoke(TranslationSettingsDialog, activity, choices,
                    { option: TranslationModelOption -> selected = option })
            }
            waitUntil { editFields().size == 1 }
            setText(editFields().single(), "BETA")
            click(requireNotNull(waitForText("Beta · beta-2")))
            waitUntil { selected != null }
            assertEquals("beta-2", selected?.id)
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    @Test
    fun 设置界面保存当前账号的供应商配置() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val original = AppData.INSTANCE.loggedUser
        val owner = "test-${UUID.randomUUID()}"
        val user = User().apply { id = owner }
        val store = AndroidTranslationAccountStore(context)
        val activity = instrumentation.startActivitySync(
            Intent(context, AboutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        try {
            instrumentation.runOnMainSync {
                AppData.INSTANCE.loggedUser = user
                TranslationSettingsDialog.show(activity)
            }
            val add = waitForText(activity.getString(R.string.translation_add_account))
            assertNotNull(add)
            click(requireNotNull(add))
            waitUntil { editFields().size == 3 }
            setText(editFields()[0], "https://example.com/v1")
            setText(editFields()[1], "test-model")
            setText(editFields()[2], "test-key")
            click(requireNotNull(waitForText(activity.getString(R.string.translation_save))))
            waitUntil { store.list(owner).isNotEmpty() }
            val account = store.list(owner).single()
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
            waitForText(activity.getString(R.string.translation_delete_confirm))
            val deleteButtons = InstrumentationRegistry.getInstrumentation().uiAutomation.rootInActiveWindow
                .findAccessibilityNodeInfosByText(activity.getString(R.string.translation_delete))
            click(deleteButtons.last())
            waitUntil { store.list(owner).isEmpty() }
        } finally {
            store.list(owner).forEach { store.delete(owner, it.id) }
            instrumentation.runOnMainSync { AppData.INSTANCE.loggedUser = original; activity.finish() }
        }
    }

    private fun waitForText(text: String): AccessibilityNodeInfo? {
        var result: AccessibilityNodeInfo? = null
        waitUntil {
            result = InstrumentationRegistry.getInstrumentation().uiAutomation.rootInActiveWindow
                ?.findAccessibilityNodeInfosByText(text)?.firstOrNull { it.text?.toString() == text }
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
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isClickable) target = target.parent
        check(target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)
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
