package com.thirtydegreesray.openhub.translation

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** 翻译凭据使用独立的 Keystore 密钥，密文位于不参与备份的目录。 */
class AndroidTranslationSecretStore(context: Context) : TranslationSecretStore {
    private val directory = File(context.applicationContext.noBackupFilesDir, "translation-secrets")

    fun saveApiKey(secretRef: String, apiKey: CharArray) = synchronized(lock) {
        require(secretRef.isNotBlank() && apiKey.isNotEmpty()) { "凭据引用和密钥不能为空" }
        check(directory.isDirectory || directory.mkdirs()) { "无法创建翻译凭据目录" }
        val store = keyStore()
        val key = (store.getKey(KEY_ALIAS, null) as? SecretKey) ?: run {
            val existingFiles = directory.listFiles() ?: error("无法读取翻译凭据目录")
            check(existingFiles.isEmpty()) { "翻译凭据的加密密钥不可用" }
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).apply {
                init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build())
            }.generateKey()
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(secretRef.toByteArray(StandardCharsets.UTF_8))
        val encoded = StandardCharsets.UTF_8.encode(java.nio.CharBuffer.wrap(apiKey))
        val plain = ByteArray(encoded.remaining()).also { encoded.get(it) }
        try {
            val ciphertext = cipher.doFinal(plain)
            val payload = byteArrayOf(cipher.iv.size.toByte()) + cipher.iv + ciphertext
            val file = AtomicFile(secretFile(secretRef))
            val stream = file.startWrite()
            try {
                stream.write(payload)
                stream.fd.sync()
                file.finishWrite(stream)
            } catch (failure: Exception) {
                file.failWrite(stream)
                throw failure
            }
            check(file.readFully().contentEquals(payload)) { "翻译凭据提交失败" }
        } finally {
            plain.fill(0)
            if (encoded.hasArray()) encoded.array().fill(0)
        }
    }

    override suspend fun getApiKey(secretRef: String): CharArray = synchronized(lock) {
        require(secretRef.isNotBlank()) { "凭据引用不能为空" }
        val payload = AtomicFile(secretFile(secretRef)).readFully()
        require(payload.isNotEmpty()) { "翻译凭据损坏" }
        val ivLength = payload[0].toInt() and 0xff
        require(ivLength == 12 && payload.size >= 1 + ivLength + 16) { "翻译凭据损坏" }
        val key = keyStore().getKey(KEY_ALIAS, null) as? SecretKey
            ?: error("翻译凭据的加密密钥不可用")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, payload, 1, ivLength))
        cipher.updateAAD(secretRef.toByteArray(StandardCharsets.UTF_8))
        val plain = cipher.doFinal(payload, 1 + ivLength, payload.size - 1 - ivLength)
        try {
            val decoded = StandardCharsets.UTF_8.decode(ByteBuffer.wrap(plain))
            CharArray(decoded.remaining()).also {
                decoded.get(it)
                if (decoded.hasArray()) decoded.array().fill('\u0000')
            }
        } finally {
            plain.fill(0)
        }
    }

    fun deleteApiKey(secretRef: String) = synchronized(lock) {
        require(secretRef.isNotBlank()) { "凭据引用不能为空" }
        AtomicFile(secretFile(secretRef)).delete()
    }

    private fun secretFile(secretRef: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(secretRef.toByteArray(StandardCharsets.UTF_8))
        return File(directory, hash.joinToString("") { "%02x".format(it) })
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "openhub.translation.secrets.v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        val lock = Any()
    }
}
