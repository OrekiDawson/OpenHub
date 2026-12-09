package com.thirtydegreesray.openhub.translation

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AndroidTranslationSecretStoreTest {
    @Test
    fun 凭据加密存储且账号隔离() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = "test-${UUID.randomUUID()}"
        val second = "test-${UUID.randomUUID()}"
        val store = AndroidTranslationSecretStore(context)
        try {
            store.saveApiKey(first, "first-secret-密钥".toCharArray())
            store.saveApiKey(second, "second-secret".toCharArray())
            val reopened = AndroidTranslationSecretStore(context)
            assertArrayEquals("first-secret-密钥".toCharArray(), reopened.getApiKey(first))
            assertArrayEquals("second-secret".toCharArray(), reopened.getApiKey(second))
            val directory = File(context.noBackupFilesDir, "translation-secrets")
            assertFalse(directory.listFiles().orEmpty().any { it.readBytes().toString(Charsets.UTF_8).contains("first-secret") })
            store.saveApiKey(first, "replacement".toCharArray())
            assertArrayEquals("replacement".toCharArray(), reopened.getApiKey(first))
            fun fileFor(ref: String): File {
                val hash = MessageDigest.getInstance("SHA-256").digest(ref.toByteArray(Charsets.UTF_8))
                return File(directory, hash.joinToString("") { "%02x".format(it) })
            }
            fileFor(first).writeBytes(fileFor(second).readBytes())
            assertThrows(javax.crypto.AEADBadTagException::class.java) { runBlocking { reopened.getApiKey(first) } }
            store.deleteApiKey(first)
            assertThrows(java.io.FileNotFoundException::class.java) { runBlocking { reopened.getApiKey(first) } }
            assertArrayEquals("second-secret".toCharArray(), reopened.getApiKey(second))
        } finally {
            store.deleteApiKey(first)
            store.deleteApiKey(second)
        }
    }
}
