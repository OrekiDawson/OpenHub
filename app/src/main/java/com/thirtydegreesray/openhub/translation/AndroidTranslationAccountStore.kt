package com.thirtydegreesray.openhub.translation

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** 保存各 GitHub 账号的翻译配置；API Key 只由独立的加密存储管理。 */
class AndroidTranslationAccountStore(context: Context) {
    private data class SavedAccount(val account: TranslationAccount, val favorites: Set<String> = emptySet())

    private val file = AtomicFile(File(context.applicationContext.noBackupFilesDir, "translation-accounts.json"))
    private val secrets = AndroidTranslationSecretStore(context)

    fun list(githubAccountId: String): List<TranslationAccount> = synchronized(lock) {
        require(githubAccountId.isNotBlank()) { "GitHub 账号不能为空" }
        read().map(SavedAccount::account).filter { it.githubAccountId == githubAccountId }
    }

    internal fun requireCurrent(account: TranslationAccount) = synchronized(lock) {
        val accounts = accountSnapshots[file.baseFile] ?: read().map(SavedAccount::account)
        require(account in accounts) { "翻译配置已更改" }
    }

    fun favoriteModels(account: TranslationAccount): Set<String> = synchronized(lock) {
        requireNotNull(read().firstOrNull { it.account == account }) { "翻译配置已更改" }.favorites
    }

    fun setModelFavorite(account: TranslationAccount, modelId: String, favorite: Boolean): Set<String> = synchronized(lock) {
        require(modelId.isNotBlank()) { "模型 ID 不能为空" }
        val accounts = read()
        val record = requireNotNull(accounts.firstOrNull { it.account == account }) { "翻译配置已更改" }
        val favorites = if (favorite) record.favorites + modelId else record.favorites - modelId
        if (record.favorites != favorites) {
            write(accounts.map { if (it === record) record.copy(favorites = favorites) else it })
        }
        favorites
    }

    /** 新配置必须提供密钥；编辑时可省略密钥以保留现有凭据。 */
    fun save(account: TranslationAccount, apiKey: CharArray?): TranslationAccount = synchronized(lock) {
        require(account.id.isNotBlank() && account.githubAccountId.isNotBlank()) { "账号标识不能为空" }
        require(account.providerId.isNotBlank() && account.serviceRegionId.isNotBlank() && account.modelName.isNotBlank()) {
            "供应商、区域和模型不能为空"
        }
        require(account.protocol in setOf(TranslationProtocol.OPENAI_AUTO, TranslationProtocol.OPENAI_CHAT_COMPLETIONS,
            TranslationProtocol.OPENAI_RESPONSES, TranslationProtocol.ANTHROPIC_MESSAGES, TranslationProtocol.GEMINI_NATIVE)) { "当前配置不支持此协议" }
        OpenAiEndpointAddress.parse(account.baseUrl, account.allowLocalHttp)
        val accounts = read()
        val previousRecord = accounts.firstOrNull { it.account.id == account.id }
        val previous = previousRecord?.account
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
            val favorites = previousRecord?.takeIf {
                val original = it.account
                original.providerId == saved.providerId && original.serviceRegionId == saved.serviceRegionId &&
                    original.baseUrl == saved.baseUrl && original.protocol == saved.protocol
            }?.favorites.orEmpty()
            write(accounts.filterNot { it.account.id == saved.id } + SavedAccount(saved, favorites))
        } catch (failure: Exception) {
            // 无法确认磁盘状态时保留新旧密钥，以免破坏仍引用其中一个的配置。
            if (apiKey != null && runCatching { read().none { it.account.secretRef == newSecretRef } }.getOrDefault(false)) {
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
        val record = accounts.firstOrNull {
            it.account.id == accountId && it.account.githubAccountId == githubAccountId
        } ?: return@synchronized
        val account = record.account
        require(expectedVersion == null || expectedVersion == account.configVersion) { "翻译配置已更改，请重新打开后再删除" }
        write(accounts.filterNot { it === record })
        runCatching { secrets.deleteApiKey(account.secretRef) }
    }

    private fun read(): List<SavedAccount> = readFromDisk().also(::recordSnapshot)

    private fun readFromDisk(): List<SavedAccount> {
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) return emptyList()
        val values = JSONArray(file.readFully().toString(Charsets.UTF_8))
        return (0 until values.length()).map { index ->
            val item = values.getJSONObject(index)
            val account = TranslationAccount(
                id = item.getString("id"), githubAccountId = item.getString("githubAccountId"),
                providerId = item.getString("providerId"), serviceRegionId = item.getString("serviceRegionId"),
                baseUrl = item.getString("baseUrl"), modelName = item.getString("modelName"),
                protocol = TranslationProtocol.valueOf(item.getString("protocol")), secretRef = item.getString("secretRef"),
                configVersion = item.getLong("configVersion"), allowLocalHttp = item.getBoolean("allowLocalHttp"),
                limits = TranslationLimits(
                    timeoutSeconds = item.optInt("timeoutSeconds", TranslationLimits.DEFAULT_TIMEOUT_SECONDS),
                    concurrency = item.optInt("concurrency", TranslationLimits.DEFAULT_CONCURRENCY),
                    maxOutputTokens = if (item.isNull("maxOutputTokens")) null else item.getInt("maxOutputTokens"),
                ),
            )
            val favorites = item.optJSONArray("favoriteModels")
            SavedAccount(account, if (favorites == null) emptySet() else
                (0 until favorites.length()).mapTo(mutableSetOf()) { favorites.getString(it) })
        }
    }

    private fun write(accounts: List<SavedAccount>) {
        val values = JSONArray()
        accounts.forEach { (account, favorites) ->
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
                put("timeoutSeconds", account.limits.timeoutSeconds)
                put("concurrency", account.limits.concurrency)
                put("maxOutputTokens", account.limits.maxOutputTokens)
                put("favoriteModels", JSONArray(favorites.sorted()))
            })
        }
        val contents = values.toString().toByteArray(Charsets.UTF_8)
        // 失败时下一次授权检查重新读取原子文件。
        accountSnapshots.remove(file.baseFile)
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
        recordSnapshot(accounts)
    }

    private fun recordSnapshot(accounts: List<SavedAccount>) {
        accountSnapshots[file.baseFile] = accounts.map(SavedAccount::account)
    }

    private companion object {
        val lock = Any()
        val accountSnapshots = mutableMapOf<File, List<TranslationAccount>>()
    }
}
