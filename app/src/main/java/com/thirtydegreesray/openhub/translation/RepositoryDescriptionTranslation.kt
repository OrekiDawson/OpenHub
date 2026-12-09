package com.thirtydegreesray.openhub.translation

import android.app.Activity
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.thirtydegreesray.openhub.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import java.util.function.BooleanSupplier
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.coroutines.coroutineContext

/** 用户主动翻译仓库简介；结果仅显示在对话框中。 */
object RepositoryDescriptionTranslation {
    private val googleWeb = GoogleWebTranslation()
    @JvmStatic
    fun show(activity: Activity, repository: String, description: String, isCurrent: BooleanSupplier) {
        val owner = currentOwner() ?: return
        if (repository.isBlank() || description.isBlank() || !isCurrent.asBoolean) return
        val protected = try {
            ProtectedDescription.create(description)
        } catch (_: IllegalArgumentException) {
            Toast.makeText(activity, R.string.translation_failed, Toast.LENGTH_LONG).show()
            return
        }
        val store = AndroidTranslationAccountStore(activity.applicationContext)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val loading = AlertDialog.Builder(activity).setMessage(R.string.translation_loading_accounts)
            .setNegativeButton(R.string.cancel, null).create()
        loading.setOnDismissListener { scope.cancel() }
        loading.show()
        scope.launch {
            val accounts = withContext(Dispatchers.IO) { runCatching { store.list(owner) } }
            if (currentOwner() != owner || activity.isFinishing || activity.isDestroyed || !isCurrent.asBoolean) {
                loading.dismiss()
                scope.cancel()
                return@launch
            }
            loading.setOnDismissListener(null)
            loading.dismiss()
            val choices = accounts.getOrElse {
                Toast.makeText(activity, R.string.translation_storage_error, Toast.LENGTH_LONG).show()
                emptyList()
            }
            val labels = listOf(activity.getString(R.string.translation_offline_engine),
                activity.getString(R.string.translation_google_web_engine)) + choices.map { account ->
                val name = TranslationProviderRegistry.find(account.providerId)?.brandName ?: account.providerId
                "$name · ${account.modelName}\n${account.baseUrl}"
            }
            val selector = AlertDialog.Builder(activity).setTitle(R.string.translation_choose_account)
                .setItems(labels.toTypedArray()) { _, index ->
                    if (isCurrent.asBoolean && currentOwner() == owner) {
                        when (index) {
                            0 -> confirmOffline(activity, owner, description, protected, scope, isCurrent)
                            1 -> confirmGoogleWeb(activity, owner, description, protected, scope, isCurrent)
                            else -> confirm(activity, owner, repository, description, protected, choices[index - 2], store, scope, isCurrent)
                        }
                    } else scope.cancel()
                }.setNegativeButton(R.string.cancel, null).create()
            selector.setOnCancelListener { scope.cancel() }
            selector.show()
        }
    }

    private fun confirmGoogleWeb(activity: Activity, owner: String, description: String, protected: ProtectedDescription,
                                 scope: CoroutineScope, isCurrent: BooleanSupplier) {
        val dialog = AlertDialog.Builder(activity).setTitle(R.string.translation_google_web_engine)
            .setMessage(R.string.translation_google_web_confirmation)
            .setNegativeButton(R.string.cancel) { _, _ -> scope.cancel() }
            .setPositiveButton(R.string.translation_send) { _, _ ->
                if (currentOwner() != owner || activity.isFinishing || activity.isDestroyed || !isCurrent.asBoolean) {
                    scope.cancel()
                    return@setPositiveButton
                }
                val target = targetLanguage(activity)
                val progress = AlertDialog.Builder(activity).setMessage(R.string.translation_in_progress)
                    .setNegativeButton(R.string.cancel, null).create()
                progress.setOnDismissListener { scope.cancel() }
                progress.show()
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { protected.restore(googleWeb.translate(protected.text, target)) }
                    }
                    coroutineContext.ensureActive()
                    if (currentOwner() != owner || activity.isFinishing || activity.isDestroyed || !isCurrent.asBoolean) {
                        progress.dismiss()
                        scope.cancel()
                        return@launch
                    }
                    progress.setOnDismissListener(null)
                    progress.dismiss()
                    val translated = result.getOrElse {
                        Toast.makeText(activity, if (it is GoogleWebRateLimitException) R.string.translation_google_web_rate_limited
                            else R.string.translation_failed, Toast.LENGTH_LONG).show()
                        scope.cancel()
                        return@launch
                    }
                    showResult(activity, description, translated, scope)
                }
            }.create()
        dialog.setOnCancelListener { scope.cancel() }
        dialog.show()
    }

    private fun confirmOffline(activity: Activity, owner: String, description: String, protected: ProtectedDescription,
                               scope: CoroutineScope, isCurrent: BooleanSupplier) {
        val dialog = AlertDialog.Builder(activity).setTitle(R.string.translation_offline_engine)
            .setMessage(R.string.translation_offline_confirmation)
            .setNegativeButton(R.string.cancel) { _, _ -> scope.cancel() }
            .setPositiveButton(R.string.translation_send) { _, _ ->
                if (currentOwner() != owner || activity.isFinishing || activity.isDestroyed || !isCurrent.asBoolean) {
                    scope.cancel()
                    return@setPositiveButton
                }
                val target = targetLanguage(activity)
                val conditions = OfflineTranslation.downloadConditions(activity.applicationContext)
                val progress = AlertDialog.Builder(activity).setMessage(R.string.translation_in_progress)
                    .setNegativeButton(R.string.cancel, null).create()
                progress.setOnDismissListener { scope.cancel() }
                progress.show()
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { protected.restore(OfflineTranslation.translate(description, protected.text, target, conditions)) }
                    }
                    coroutineContext.ensureActive()
                    if (currentOwner() != owner || activity.isFinishing || activity.isDestroyed || !isCurrent.asBoolean) {
                        progress.dismiss()
                        scope.cancel()
                        return@launch
                    }
                    progress.setOnDismissListener(null)
                    progress.dismiss()
                    val translated = result.getOrElse {
                        Toast.makeText(activity, R.string.translation_offline_failed, Toast.LENGTH_LONG).show()
                        scope.cancel()
                        return@launch
                    }
                    showResult(activity, description, translated, scope)
                }
            }.create()
        dialog.setOnCancelListener { scope.cancel() }
        dialog.show()
    }

    private fun confirm(activity: Activity, owner: String, repository: String, description: String, protected: ProtectedDescription,
                        account: TranslationAccount, store: AndroidTranslationAccountStore, scope: CoroutineScope,
                        isCurrent: BooleanSupplier) {
        val notice = activity.getString(R.string.translation_send_confirmation, account.baseUrl)
        val dialog = AlertDialog.Builder(activity).setTitle(R.string.translation_confirm_title).setMessage(notice)
            .setNegativeButton(R.string.cancel) { _, _ -> scope.cancel() }
            .setPositiveButton(R.string.translation_send) { _, _ ->
                translate(activity, owner, repository, description, protected, account, store, scope, isCurrent)
            }.create()
        dialog.setOnCancelListener { scope.cancel() }
        dialog.show()
    }

    private fun translate(activity: Activity, owner: String, repository: String, description: String, protected: ProtectedDescription,
                          account: TranslationAccount, store: AndroidTranslationAccountStore, scope: CoroutineScope,
                          isCurrent: BooleanSupplier) {
        if (currentOwner() != owner || activity.isFinishing || activity.isDestroyed || !isCurrent.asBoolean) { scope.cancel(); return }
        val targetLanguage = targetLanguage(activity)
        val progress = AlertDialog.Builder(activity).setMessage(R.string.translation_in_progress)
            .setNegativeButton(R.string.cancel, null).create()
        progress.setOnDismissListener { scope.cancel() }
        progress.show()
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    require(store.list(owner).any { it == account }) { "翻译配置已更改" }
                    val source = TranslationSource(owner, repository, TranslationVisibility.UNKNOWN)
                    val consent = PrivateContentConsent(owner, account.id, account.providerId, account.serviceRegionId,
                        account.baseUrl, account.configVersion)
                    val request = TranslationRequest(account, protected.text, null, targetLanguage,
                        1024, source, consent)
                    val provider = KoogTranslationProvider(AndroidTranslationSecretStore(activity.applicationContext),
                        InMemoryProtocolCapabilityCache())
                    protected.restore(provider.translate(request).text)
                }
            }
            coroutineContext.ensureActive()
            if (currentOwner() != owner || activity.isFinishing || activity.isDestroyed || !isCurrent.asBoolean) {
                progress.dismiss()
                scope.cancel()
                return@launch
            }
            progress.setOnDismissListener(null)
            progress.dismiss()
            val translated = result.getOrElse {
                Toast.makeText(activity, R.string.translation_failed, Toast.LENGTH_LONG).show()
                scope.cancel()
                return@launch
            }
            showResult(activity, description, translated, scope)
        }
    }

    private fun showResult(activity: Activity, description: String, translated: String, scope: CoroutineScope) {
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (20 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding / 2, padding, 0)
            addView(TextView(activity).apply { setText(R.string.translation_original); setTextIsSelectable(true); append("\n$description") })
            addView(TextView(activity).apply { setText(R.string.translation_result); setTextIsSelectable(true); append("\n$translated") })
        }
        AlertDialog.Builder(activity).setTitle(R.string.translation_result).setView(content)
            .setNeutralButton(R.string.translation_copy) { _, _ ->
                (activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText(activity.getString(R.string.translation_result), translated))
            }
            .setPositiveButton(android.R.string.ok, null).setOnDismissListener { scope.cancel() }.show()
    }
    private fun currentOwner(): String? = TranslationSession.currentOwner()

    internal fun targetLanguage(context: Context): String = context.resources.configuration.locales[0].toLanguageTag()
}
