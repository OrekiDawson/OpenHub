package com.thirtydegreesray.openhub.translation

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** 保存各 GitHub 账号的翻译配置；API Key 只由独立的加密存储管理。 */
class AndroidTranslationAccountStore(context: Context) {
    private val file = AtomicFile(File(context.applicationContext.noBackupFilesDir, "translation-accounts.json"))
    private val secrets = AndroidTranslationSecretStore(context)

    fun list(githubAccountId: String): List<TranslationAccount> = synchronized(lock) {
        require(githubAccountId.isNotBlank()) { "GitHub 账号不能为空" }
        read().filter { it.githubAccountId == githubAccountId }
    }

    /** 新配置必须提供密钥；编辑时可省略密钥以保留现有凭据。 */
    fun save(account: TranslationAccount, apiKey: CharArray?): TranslationAccount = synchronized(lock) {
        require(account.id.isNotBlank() && account.githubAccountId.isNotBlank()) { "账号标识不能为空" }
        require(account.providerId.isNotBlank() && account.serviceRegionId.isNotBlank() && account.modelName.isNotBlank()) {
            "供应商、区域和模型不能为空"
        }
        require(account.protocol in setOf(TranslationProtocol.OPENAI_AUTO, TranslationProtocol.OPENAI_CHAT_COMPLETIONS,
            TranslationProtocol.OPENAI_RESPONSES, TranslationProtocol.ANTHROPIC_MESSAGES)) { "当前配置不支持此协议" }
        OpenAiEndpointAddress.parse(account.baseUrl, account.allowLocalHttp)
        val accounts = read()
        val previous = accounts.firstOrNull { it.id == account.id }
        require(previous == null || previous.githubAccountId == account.githubAccountId) { "不能修改其他 GitHub 账号的配置" }
        require(previous == null && account.configVersion == 0L || previous != null && previous.configVersion == account.configVersion) {
            "翻译配置已更改，请重新打开后再保存"
        }
        require(apiKey?.isNotEmpty() == true || previous != null) { "新配置必须提供 API Key" }
        if (previous != null && apiKey == null) {
            require(previous.providerId == account.providerId && previous.serviceRegionId == account.serviceRegionId &&
                previous.baseUrl == account.baseUrl) { "更改供应商、区域或地址时必须重新输入 API Key" }
        }
        val newSecretRef = if (apiKey != null) UUID.randomUUID().toString() else previous!!.secretRef
        require(apiKey == null || apiKey.isNotEmpty()) { "API Key 不能为空" }
        val saved = account.copy(secretRef = newSecretRef, configVersion = (previous?.configVersion ?: 0) + 1)
        if (apiKey != null) {
            try {
                secrets.saveApiKey(newSecretRef, apiKey)
            } catch (failure: Exception) {
                // 配置尚未写入，此次新分配的引用可以直接清理。
                runCatching { secrets.deleteApiKey(newSecretRef) }
                throw failure
            }
        }
        try {
            write(accounts.filterNot { it.id == saved.id } + saved)
        } catch (failure: Exception) {
            // 无法确认磁盘状态时保留新旧密钥，以免破坏仍引用其中一个的配置。
            if (apiKey != null && runCatching { read().none { it.secretRef == newSecretRef } }.getOrDefault(false)) {
                runCatching { secrets.deleteApiKey(newSecretRef) }
            }
            throw failure
        }
        if (apiKey != null && previous != null) runCatching { secrets.deleteApiKey(previous.secretRef) }
        saved
    }

    fun delete(githubAccountId: String, accountId: String, expectedVersion: Long? = null) = synchronized(lock) {
        require(githubAccountId.isNotBlank() && accountId.isNotBlank()) { "账号标识不能为空" }
        val accounts = read()
        val account = accounts.firstOrNull { it.id == accountId && it.githubAccountId == githubAccountId } ?: return@synchronized
        require(expectedVersion == null || expectedVersion == account.configVersion) { "翻译配置已更改，请重新打开后再删除" }
        write(accounts.filterNot { it.id == account.id })
        runCatching { secrets.deleteApiKey(account.secretRef) }
    }

    private fun read(): List<TranslationAccount> {
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) return emptyList()
        val values = JSONArray(file.readFully().toString(Charsets.UTF_8))
        return (0 until values.length()).map { index ->
            val item = values.getJSONObject(index)
            TranslationAccount(
                id = item.getString("id"), githubAccountId = item.getString("githubAccountId"),
                providerId = item.getString("providerId"), serviceRegionId = item.getString("serviceRegionId"),
                baseUrl = item.getString("baseUrl"), modelName = item.getString("modelName"),
                protocol = TranslationProtocol.valueOf(item.getString("protocol")), secretRef = item.getString("secretRef"),
                configVersion = item.getLong("configVersion"), allowLocalHttp = item.getBoolean("allowLocalHttp"),
            )
        }
    }

    private fun write(accounts: List<TranslationAccount>) {
        val values = JSONArray()
        accounts.forEach { account ->
            values.put(JSONObject().apply {
                put("id", account.id)
                put("githubAccountId", account.githubAccountId)
                put("providerId", account.providerId)
                put("serviceRegionId", account.serviceRegionId)
                put("baseUrl", account.baseUrl)
                put("modelName", account.modelName)
                put("protocol", account.protocol.name)
                put("secretRef", account.secretRef)
                put("configVersion", account.configVersion)
                put("allowLocalHttp", account.allowLocalHttp)
            })
        }
        val contents = values.toString().toByteArray(Charsets.UTF_8)
        val stream = file.startWrite()
        try {
            stream.write(contents)
            stream.fd.sync()
            file.finishWrite(stream)
        } catch (failure: Exception) {
            file.failWrite(stream)
            throw failure
        }
        check(file.readFully().contentEquals(contents)) { "翻译配置提交失败" }
    }

    private companion object { val lock = Any() }
}
