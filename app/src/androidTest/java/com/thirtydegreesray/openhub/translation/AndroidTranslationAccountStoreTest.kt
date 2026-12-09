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
    fun 配置隔离且密钥轮换不会暴露明文() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = AndroidTranslationAccountStore(context)
        val secrets = AndroidTranslationSecretStore(context)
        val owner = "github-${UUID.randomUUID()}"
        val other = "github-${UUID.randomUUID()}"
        val id = UUID.randomUUID().toString()
        val input = TranslationAccount(id, owner, "custom", "default", "https://example.com/v1", "model-a",
            TranslationProtocol.OPENAI_CHAT_COMPLETIONS, "", 0)
        try {
            val first = store.save(input, "test-secret-first".toCharArray())
            assertEquals(1L, first.configVersion)
            assertArrayEquals("test-secret-first".toCharArray(), secrets.getApiKey(first.secretRef))
            assertEquals(listOf(first), AndroidTranslationAccountStore(context).list(owner))
            assertTrueEmpty(store.list(other))
            assertThrows(IllegalArgumentException::class.java) { store.save(first.copy(githubAccountId = other), null) }
            assertThrows(IllegalArgumentException::class.java) { store.save(first.copy(baseUrl = "https://other.example/v1"), null) }
            assertEquals(listOf(first), store.list(owner))
            val edited = store.save(first.copy(modelName = "model-b"), null)
            assertEquals(first.secretRef, edited.secretRef)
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
            assertTrueEmpty(store.list(owner))
            assertThrows(java.io.FileNotFoundException::class.java) { runBlocking { secrets.getApiKey(rotated.secretRef) } }
        } finally {
            store.delete(owner, id)
        }
        Unit
    }

    private fun assertTrueEmpty(accounts: List<TranslationAccount>) = assertEquals(emptyList<TranslationAccount>(), accounts)
}
