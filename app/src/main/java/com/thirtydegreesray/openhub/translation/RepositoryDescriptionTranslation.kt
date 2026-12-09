package com.thirtydegreesray.openhub.translation

import android.app.Activity
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.ui.widget.ScreenDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import java.util.function.BooleanSupplier
import android.content.Context
import kotlin.coroutines.coroutineContext

/** 用户主动翻译仓库简介；结果仅显示在对话框中。 */
object RepositoryDescriptionTranslation {
    private val googleWeb = GoogleWebTranslation()
    private val protocolCapabilities = InMemoryProtocolCapabilityCache()
    private var aiRepository: TranslationRepository? = null

    // 从主线程初始化一次，缓存命中时直接返回已经验证过的译文。
    private fun translationRepository(context: Context): TranslationRepository =
        aiRepository ?: TranslationRepository(
            TranslationProvider { request ->
                val protected = ProtectedDescription.create(request.text)
                val provider = KoogTranslationProvider(AndroidTranslationSecretStore(context), protocolCapabilities)
                val result = provider.translate(request.copy(text = protected.text))
                result.copy(text = protected.restore(result.text))
            },
            BoundedTranslationCache(),
        ).also { aiRepository = it }
    @JvmStatic
    fun show(activity: Activity, repository: String, description: String, isCurrent: BooleanSupplier) =
        show(activity, repository, description, isCurrent, forceRefresh = false)

    private fun show(activity: Activity, repository: String, description: String, isCurrent: BooleanSupplier,
                     forceRefresh: Boolean, dismissPreviousPreview: () -> Unit = {}) {
        val owner = currentOwner() ?: return
        fun current() = currentOwner() == owner && !activity.isFinishing && !activity.isDestroyed && isCurrent.asBoolean
        if (repository.isBlank() || description.isBlank() || !current()) return
        val protected = try {
            ProtectedDescription.create(description)
        } catch (_: IllegalArgumentException) {
            Toast.makeText(activity, R.string.translation_failed, Toast.LENGTH_LONG).show()
            return
        }
        val store = AndroidTranslationAccountStore(activity.applicationContext)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val showResult: (String, TranslationUsage?) -> Unit = { translated, usage ->
            dismissPreviousPreview()
            TranslationPreview.create(activity, description, translated, startBilingual = true, usage = usage,
                onRetry = { dismissPrevious ->
                    if (current()) show(activity, repository, description, isCurrent, forceRefresh = true, dismissPreviousPreview = dismissPrevious)
                },
                onDismiss = { scope.cancel() }).show()
        }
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
                            0 -> confirmOffline(activity, owner, description, protected, scope, isCurrent, showResult)
                            1 -> confirmGoogleWeb(activity, owner, protected, scope, isCurrent, showResult)
                            else -> confirm(activity, owner, repository, description, choices[index - 2], store, scope,
                                isCurrent, forceRefresh, showResult)
                        }
                    } else scope.cancel()
                }.setNegativeButton(R.string.cancel, null).create()
            selector.setOnCancelListener { scope.cancel() }
            selector.show()
        }
    }

    private fun confirmGoogleWeb(activity: Activity, owner: String, protected: ProtectedDescription,
                                 scope: CoroutineScope, isCurrent: BooleanSupplier, showResult: (String, TranslationUsage?) -> Unit) {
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
                    val lifecycle = (activity as? LifecycleOwner)?.lifecycle
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_DESTROY) scope.cancel()
                    }
                    lifecycle?.addObserver(observer)
                    val sessionIsCurrent = {
                        currentOwner() == owner && !activity.isFinishing && !activity.isDestroyed && isCurrent.asBoolean
                    }
                    val translated = try {
                        // 在主线程读取账号和页面状态。HTTP 调用由 OkHttp 异步执行。
                        protected.restore(googleWeb.translate(protected.text, target, sessionIsCurrent))
                    } catch (cancelled: CancellationException) {
                        scope.cancel()
                        throw cancelled
                    } catch (failure: Exception) {
                        if (sessionIsCurrent()) {
                            Toast.makeText(activity, if (failure is GoogleWebRateLimitException) R.string.translation_google_web_rate_limited
                                else R.string.translation_failed, Toast.LENGTH_LONG).show()
                        }
                        scope.cancel()
                        return@launch
                    } finally {
                        lifecycle?.removeObserver(observer)
                        progress.setOnDismissListener(null)
                        progress.dismiss()
                    }
                    if (sessionIsCurrent()) {
                        showResult(translated, null)
                    } else {
                        scope.cancel()
                    }
                }
            }.create()
        dialog.setOnCancelListener { scope.cancel() }
        dialog.show()
    }

    private fun confirmOffline(activity: Activity, owner: String, description: String, protected: ProtectedDescription,
                               scope: CoroutineScope, isCurrent: BooleanSupplier, showResult: (String, TranslationUsage?) -> Unit) {
        val target = targetLanguage(activity)
        if (!OfflineTranslation.supportsTarget(target)) {
            scope.cancel()
            ScreenDialog.Builder(activity).setTitle(R.string.translation_offline_engine)
                .setMessage(R.string.translation_offline_target_unsupported)
                .setPositiveButton(android.R.string.ok, null).show()
            return
        }
        val dialog = AlertDialog.Builder(activity).setTitle(R.string.translation_offline_engine)
            .setMessage(R.string.translation_offline_confirmation)
            .setNegativeButton(R.string.cancel) { _, _ -> scope.cancel() }
            .setPositiveButton(R.string.translation_send) { _, _ ->
                if (currentOwner() != owner || activity.isFinishing || activity.isDestroyed || !isCurrent.asBoolean) {
                    scope.cancel()
                    return@setPositiveButton
                }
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
                    showResult(translated, null)
                }
            }.create()
        dialog.setOnCancelListener { scope.cancel() }
        dialog.show()
    }

    private fun confirm(activity: Activity, owner: String, repository: String, description: String,
                        account: TranslationAccount, store: AndroidTranslationAccountStore, scope: CoroutineScope,
                        isCurrent: BooleanSupplier, forceRefresh: Boolean, showResult: (String, TranslationUsage?) -> Unit) {
        val notice = activity.getString(R.string.translation_send_confirmation, account.baseUrl)
        val dialog = AlertDialog.Builder(activity).setTitle(R.string.translation_confirm_title).setMessage(notice)
            .setNegativeButton(R.string.cancel) { _, _ -> scope.cancel() }
            .setPositiveButton(R.string.translation_send) { _, _ ->
                translate(activity, owner, repository, description, account, store, scope, isCurrent, forceRefresh, showResult)
            }.create()
        dialog.setOnCancelListener { scope.cancel() }
        dialog.show()
    }

    private fun translate(activity: Activity, owner: String, repository: String, description: String,
                          account: TranslationAccount, store: AndroidTranslationAccountStore, scope: CoroutineScope,
                          isCurrent: BooleanSupplier, forceRefresh: Boolean, showResult: (String, TranslationUsage?) -> Unit) {
        if (currentOwner() != owner || activity.isFinishing || activity.isDestroyed || !isCurrent.asBoolean) { scope.cancel(); return }
        val targetLanguage = targetLanguage(activity)
        val translations = translationRepository(activity.applicationContext)
        val progress = AlertDialog.Builder(activity).setMessage(R.string.translation_in_progress)
            .setNegativeButton(R.string.cancel, null).create()
        progress.setOnDismissListener { scope.cancel() }
        progress.show()
        scope.launch {
            val usage = TranslationUsage()
            val result = withContext(Dispatchers.IO + usage) {
                runCatching {
                    store.requireCurrent(account)
                    val source = TranslationSource(owner, "description/$repository", TranslationVisibility.UNKNOWN)
                    val consent = PrivateContentConsent(owner, account.id, account.providerId, account.serviceRegionId,
                        account.baseUrl, account.configVersion)
                    val request = TranslationRequest(account, description, null, targetLanguage,
                        1024, source, consent)
                    withContext(TranslationSendGuard {
                        withContext(Dispatchers.IO) {
                            store.requireCurrent(account)
                        }
                        withContext(Dispatchers.Main) {
                            if (currentOwner() != owner || activity.isFinishing || activity.isDestroyed || !isCurrent.asBoolean) {
                                throw CancellationException()
                            }
                        }
                    }) { translations.translate(request, forceRefresh).text }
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
            val translated = result.getOrElse { failure ->
                Toast.makeText(activity, if (failure is TranslationTimeoutException) R.string.translation_cloud_timeout
                    else if (failure is TranslationOutputLimitException) R.string.translation_cloud_output_limit
                    else R.string.translation_failed, Toast.LENGTH_LONG).show()
                scope.cancel()
                return@launch
            }
            showResult(translated, usage)
        }
    }

    private fun currentOwner(): String? = TranslationSession.currentOwner()

    internal fun targetLanguage(context: Context): String = context.resources.configuration.locales[0].toLanguageTag()
}
