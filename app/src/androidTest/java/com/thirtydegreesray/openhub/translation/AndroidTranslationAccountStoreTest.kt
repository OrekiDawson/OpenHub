package com.thirtydegreesray.openhub.translation

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AndroidTranslationAccountStoreTest {
    @Test
    fun 收藏在同一翻译账号中持久保存且不更新凭据版本() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = AndroidTranslationAccountStore(context)
        val owner = "github-${UUID.randomUUID()}"
        val other = "github-${UUID.randomUUID()}"
        val account = TranslationAccount(UUID.randomUUID().toString(), owner, "custom", "default",
            "https://example.com/v1", "model-a", TranslationProtocol.OPENAI_RESPONSES, "", 0)
        var current = store.save(account, "test-key".toCharArray())
        try {
            assertEquals(emptySet<String>(), store.favoriteModels(current))
            assertEquals(setOf("model-b"), store.setModelFavorite(current, "model-b", true))
            assertEquals(listOf(current), store.list(owner))
            assertEquals(setOf("model-b"), AndroidTranslationAccountStore(context).favoriteModels(current))
            assertThrows(IllegalArgumentException::class.java) { store.favoriteModels(current.copy(githubAccountId = other)) }
            current = store.save(current.copy(modelName = "model-b"), null)
            assertEquals(setOf("model-b"), store.favoriteModels(current))
            assertEquals(emptySet<String>(), store.setModelFavorite(current, "model-b", false))
            store.setModelFavorite(current, "model-b", true)
            val previous = current
            current = store.save(current.copy(baseUrl = "https://other.example/v1"), "new-test-key".toCharArray())
            assertEquals(emptySet<String>(), store.favoriteModels(current))
            assertThrows(IllegalArgumentException::class.java) { store.setModelFavorite(previous, "model-c", true) }
        } finally {
            store.delete(owner, account.id)
        }
    }

    @Test
    fun 配置隔离且密钥轮换不会暴露明文() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = AndroidTranslationAccountStore(context)
        val sender = AndroidTranslationAccountStore(context)
        val secrets = AndroidTranslationSecretStore(context)
        val owner = "github-${UUID.randomUUID()}"
        val other = "github-${UUID.randomUUID()}"
        val id = UUID.randomUUID().toString()
        val input = TranslationAccount(id, owner, "custom", "default", "https://example.com/v1", "model-a",
            TranslationProtocol.OPENAI_CHAT_COMPLETIONS, "", 0)
        try {
            val first = store.save(input, "test-secret-first".toCharArray())
            assertEquals(1L, first.configVersion)
            sender.requireCurrent(first)
            assertThrows(IllegalArgumentException::class.java) { sender.requireCurrent(first.copy(githubAccountId = other)) }
            assertArrayEquals("test-secret-first".toCharArray(), secrets.getApiKey(first.secretRef))
            assertEquals(listOf(first), AndroidTranslationAccountStore(context).list(owner))
            assertTrueEmpty(store.list(other))
            assertThrows(IllegalArgumentException::class.java) { store.save(first.copy(githubAccountId = other), null) }
            assertThrows(IllegalArgumentException::class.java) { store.save(first.copy(baseUrl = "https://other.example/v1"), null) }
            assertEquals(listOf(first), store.list(owner))
            val limits = TranslationLimits(timeoutSeconds = 45, concurrency = 3, maxOutputTokens = 800)
            val edited = store.save(first.copy(modelName = "model-b", limits = limits), null)
            assertEquals(first.secretRef, edited.secretRef)
            assertThrows(IllegalArgumentException::class.java) { sender.requireCurrent(first) }
            sender.requireCurrent(edited)
            assertEquals(limits, AndroidTranslationAccountStore(context).list(owner).single().limits)
            assertEquals(2L, edited.configVersion)
            assertThrows(IllegalArgumentException::class.java) { store.save(first.copy(modelName = "stale"), null) }
            assertThrows(IllegalArgumentException::class.java) { store.delete(owner, id, first.configVersion) }
            assertEquals(listOf(edited), store.list(owner))
            val rotated = store.save(edited, "test-secret-second".toCharArray())
            assertEquals(3L, rotated.configVersion)
            assertArrayEquals("test-secret-second".toCharArray(), secrets.getApiKey(rotated.secretRef))
            assertThrows(java.io.FileNotFoundException::class.java) { runBlocking { secrets.getApiKey(first.secretRef) } }
            assertFalse(File(context.noBackupFilesDir, "translation-accounts.json").readText().contains("test-secret"))
            store.delete(other, id)
            assertEquals(listOf(rotated), store.list(owner))
            store.delete(owner, id)
            assertThrows(IllegalArgumentException::class.java) { sender.requireCurrent(rotated) }
            assertTrueEmpty(store.list(owner))
            assertThrows(java.io.FileNotFoundException::class.java) { runBlocking { secrets.getApiKey(rotated.secretRef) } }
        } finally {
            store.delete(owner, id)
        }
        Unit
    }

    private fun assertTrueEmpty(accounts: List<TranslationAccount>) = assertEquals(emptyList<TranslationAccount>(), accounts)
}
