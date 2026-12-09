package com.thirtydegreesray.openhub.translation

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.http.GitDataService
import com.thirtydegreesray.openhub.http.GitHubApi
import com.thirtydegreesray.openhub.util.GitHubLinks
import com.thirtydegreesray.openhub.util.MarkdownHtml
import com.thirtydegreesray.openhub.util.richtext.RichText
import androidx.appcompat.app.AlertDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import retrofit2.await
import retrofit2.Call
import java.nio.ByteBuffer
import java.util.function.BooleanSupplier

/** Markdown 正文翻译与页面生命周期绑定，所有在线发送均在用户确认后执行。 */
object MarkdownTranslationDialog {
    private val google = GoogleWebTranslation()
    private val capabilities = InMemoryProtocolCapabilityCache()
    private var repository: TranslationRepository? = null

    private data class Confirmation(
        val offline: Int,
        val google: Int? = null,
        val cloud: Int? = null,
        val title: Int = R.string.translation_confirm_title,
    )

    @JvmStatic
    fun showActionDiagnostic(
        activity: Activity,
        page: LifecycleOwner,
        selection: String,
    ) = show(
        activity, page, "actions-diagnostic", { true },
        Confirmation(R.string.translation_actions_offline_confirmation, title = R.string.translation_offline_engine),
        plainText = true,
    ) { selection }

    @JvmStatic
    fun showDescription(
        activity: Activity,
        page: LifecycleOwner,
        contentScope: String,
        markdown: String,
        isCurrent: BooleanSupplier,
    ) = show(
        activity, page, contentScope, isCurrent,
        Confirmation(R.string.translation_description_offline_confirmation,
            R.string.translation_description_google_confirmation, R.string.translation_description_cloud_confirmation),
    ) { markdown }

    @JvmStatic
    fun showComment(
        activity: Activity,
        page: LifecycleOwner,
        contentScope: String,
        markdown: String,
        isCurrent: BooleanSupplier,
    ) = show(
        activity, page, contentScope, isCurrent,
        Confirmation(R.string.translation_comment_offline_confirmation,
            R.string.translation_comment_google_confirmation, R.string.translation_comment_cloud_confirmation),
    ) { markdown }

    @JvmStatic
    fun showWikiPage(
        activity: Activity,
        page: LifecycleOwner,
        wiki: GitHubLinks.Wiki,
        markdown: String,
        isCurrent: BooleanSupplier,
    ) = show(
        activity, page, "wiki/${wiki.owner}/${wiki.repo}/${wiki.page}", isCurrent,
        Confirmation(R.string.translation_description_offline_confirmation,
            R.string.translation_description_google_confirmation, R.string.translation_description_cloud_confirmation),
        renderHtml = { GitHubLinks.wikiHtml(MarkdownHtml.renderSafePreview(it), wiki.owner, wiki.repo, wiki.htmlUrl()) },
    ) { markdown }

    @JvmStatic
    fun showCommitMessage(
        activity: Activity,
        page: LifecycleOwner,
        contentScope: String,
        markdown: String,
        isCurrent: BooleanSupplier,
    ) = show(
        activity, page, contentScope, isCurrent,
        Confirmation(R.string.translation_commit_offline_confirmation,
            R.string.translation_commit_google_confirmation, R.string.translation_commit_cloud_confirmation,
            R.string.translation_translate_commit),
    ) { markdown }

    @JvmStatic
    fun showReleaseNotes(
        activity: Activity,
        page: LifecycleOwner,
        repository: String,
        releaseId: String,
        markdown: String,
        isCurrent: BooleanSupplier,
    ) = show(
        activity, page, "release/$repository/$releaseId", isCurrent,
        Confirmation(R.string.translation_release_offline_confirmation,
            R.string.translation_release_google_confirmation, R.string.translation_release_send_confirmation),
    ) { markdown }

    @JvmStatic
    fun showFromGitHub(
        activity: Activity,
        page: LifecycleOwner,
        repositoryOwner: String,
        repositoryName: String,
        branch: String,
        isCurrent: BooleanSupplier,
    ) {
        show(activity, page, "readme/$repositoryOwner/$repositoryName/$branch", isCurrent) {
            val call: Call<ResponseBody> = GitHubApi.service(GitDataService::class.java)
                .getReadmeMarkdown(repositoryOwner, repositoryName, branch)
            val body = call.await()
            body.use { withContext(Dispatchers.IO) { readMarkdown(it) } }
        }
    }

    internal fun readMarkdown(body: ResponseBody): String {
        val source = body.source()
        require(!source.request(MAX_README_BYTES + 1)) { "README 超过单次翻译长度上限" }
        return Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(source.readByteArray())).toString()
    }

    internal fun show(
        activity: Activity,
        page: LifecycleOwner,
        contentScope: String,
        isCurrent: BooleanSupplier,
        loadMarkdown: suspend () -> String,
    ) = show(
        activity, page, contentScope, isCurrent,
        Confirmation(R.string.translation_readme_offline_confirmation,
            R.string.translation_readme_google_confirmation, R.string.translation_readme_send_confirmation),
        loadMarkdown = loadMarkdown,
    )

    private fun show(
        activity: Activity,
        page: LifecycleOwner,
        contentScope: String,
        isCurrent: BooleanSupplier,
        confirmation: Confirmation,
        renderHtml: ((String) -> String)? = null,
        plainText: Boolean = false,
        loadMarkdown: suspend () -> String,
    ) {
        val offlineOnly = confirmation.google == null
        val owner = TranslationSession.currentOwner() ?: return
        val pageLifecycle = page.lifecycle
        fun current() = pageLifecycle.currentState != Lifecycle.State.DESTROYED &&
            !activity.isFinishing && !activity.isDestroyed &&
            TranslationSession.currentOwner() == owner && isCurrent.asBoolean
        if (!current()) return

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        var closeDialog: (() -> Unit)? = null
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY) {
                scope.cancel()
                closeDialog?.invoke()
            }
        }
        pageLifecycle.addObserver(observer)
        fun stop() {
            pageLifecycle.removeObserver(observer)
            closeDialog = null
            scope.cancel()
        }
        val app = activity.applicationContext
        val store = AndroidTranslationAccountStore(app)
        val loading = AlertDialog.Builder(activity).setMessage(R.string.translation_loading_accounts)
            .setNegativeButton(R.string.cancel, null).create()
        closeDialog = { loading.dismiss() }
        loading.setOnDismissListener { stop() }
        loading.show()
        scope.launch {
            val document = try {
                if (!current()) throw CancellationException()
                val markdown = loadMarkdown()
                if (!current()) {
                    loading.dismiss()
                    stop()
                    return@launch
                }
                if (ProtectedMarkdown.isTooLong(markdown)) {
                    loading.dismiss()
                    Toast.makeText(activity, R.string.translation_markdown_too_long, Toast.LENGTH_LONG).show()
                    stop()
                    return@launch
                }
                withContext(Dispatchers.Default) {
                    if (plainText) ProtectedMarkdown.createPlainText(markdown) else ProtectedMarkdown.create(markdown)
                }
            } catch (cancelled: CancellationException) {
                loading.dismiss()
                stop()
                throw cancelled
            } catch (_: Exception) {
                loading.dismiss()
                if (current()) Toast.makeText(activity, R.string.translation_failed, Toast.LENGTH_LONG).show()
                stop()
                return@launch
            }
            val accounts = if (offlineOnly) Result.success(emptyList())
                else withContext(Dispatchers.IO) { runCatching { store.list(owner) } }
            if (!current()) {
                loading.dismiss()
                stop()
                return@launch
            }
            loading.setOnDismissListener(null)
            loading.dismiss()
            val accountList = accounts.getOrElse {
                Toast.makeText(activity, R.string.translation_storage_error, Toast.LENGTH_LONG).show()
                emptyList()
            }
            val labels = listOf(activity.getString(R.string.translation_offline_engine),
                activity.getString(R.string.translation_google_web_engine)) + accountList.map {
                val name = TranslationProviderRegistry.find(it.providerId)?.brandName ?: it.providerId
                "$name · ${it.modelName}\n${it.baseUrl}"
            }
            fun showConfirmation(index: Int) {
                val offline = index == 0
                val account = accountList.getOrNull(index - 2)
                val message = when {
                    offline -> activity.getString(confirmation.offline)
                    account == null -> activity.getString(requireNotNull(confirmation.google))
                    else -> activity.getString(requireNotNull(confirmation.cloud), account.baseUrl)
                }
                val confirm = AlertDialog.Builder(activity).setTitle(confirmation.title)
                    .setMessage(message)
                    .setNegativeButton(R.string.cancel) { _, _ -> stop() }
                    .setPositiveButton(R.string.translation_send) { _, _ ->
                        if (!current()) {
                            stop()
                            return@setPositiveButton
                        }
                        val progress = AlertDialog.Builder(activity).setMessage(R.string.translation_in_progress)
                            .setNegativeButton(R.string.cancel, null).create()
                        closeDialog = { progress.dismiss() }
                        progress.setOnDismissListener { stop() }
                        progress.show()
                        scope.launch {
                            val target = RepositoryDescriptionTranslation.targetLanguage(activity)
                            val result = try {
                                withContext(Dispatchers.Default) {
                                    val translations = if (offline) {
                                        OfflineTranslation.translateFragments(
                                            document.fragments.joinToString(" ").take(2_000), document.fragments, target,
                                            OfflineTranslation.downloadConditions(app),
                                        ) { withContext(Dispatchers.Main) { current() } }
                                    } else document.batches().flatMap { batch ->
                                        if (!withContext(Dispatchers.Main) { current() }) throw CancellationException()
                                        val translated = if (account == null) {
                                            withContext(Dispatchers.Main) { google.translate(batch.text, target, ::current) }
                                        } else {
                                            withContext(Dispatchers.IO) {
                                                require(store.list(owner).any { it == account }) { "翻译配置已更改" }
                                            }
                                            if (!withContext(Dispatchers.Main) { current() }) throw CancellationException()
                                            val source = TranslationSource(owner, contentScope, TranslationVisibility.UNKNOWN)
                                            val consent = PrivateContentConsent(owner, account.id, account.providerId,
                                                account.serviceRegionId, account.baseUrl, account.configVersion)
                                            val client = withContext(Dispatchers.Main) { translationRepository(app) }
                                            withContext(TranslationSendGuard {
                                                withContext(Dispatchers.Main) {
                                                    if (!current()) throw CancellationException()
                                                }
                                            }) {
                                                client.translate(TranslationRequest(account, batch.text, null, target, 4096,
                                                    source, consent)).text
                                            }
                                        }
                                        batch.unpack(translated)
                                    }
                                    val text = if (plainText) document.restorePlainText(translations)
                                        else document.restore(translations)
                                    text to renderHtml?.invoke(text)
                                }
                            } catch (cancelled: CancellationException) {
                                stop()
                                throw cancelled
                            } catch (failure: Exception) {
                                if (current()) Toast.makeText(activity,
                                    if (failure is GoogleWebRateLimitException) R.string.translation_google_web_rate_limited
                                    else if (offline) R.string.translation_offline_failed
                                    else R.string.translation_failed, Toast.LENGTH_LONG).show()
                                stop()
                                return@launch
                            } finally {
                                progress.setOnDismissListener(null)
                                progress.dismiss()
                            }
                            if (!current()) {
                                stop()
                                return@launch
                            }
                            val (markdown, html) = result
                            val rendered = TextView(activity).apply {
                                val padding = (20 * resources.displayMetrics.density).toInt()
                                setPadding(padding, padding / 2, padding, padding)
                                if (html == null) {
                                    text = markdown
                                    setTextIsSelectable(true)
                                } else {
                                    // 复用保留代码换行的富文本渲染，预览不自动加载图片。
                                    RichText.show(this, IMAGE_TAG.replace(html, ""), null)
                                }
                            }
                            val preview = AlertDialog.Builder(activity).setTitle(R.string.translation_result)
                                .setView(ScrollView(activity).apply { addView(rendered) })
                                .setNeutralButton(R.string.translation_copy) { _, _ ->
                                    val clipboard = activity.getSystemService(ClipboardManager::class.java)
                                    val label = activity.getString(R.string.translation_result)
                                    clipboard.setPrimaryClip(if (html == null) ClipData.newPlainText(label, markdown)
                                        else ClipData.newHtmlText(label, markdown, html))
                                }
                                .setPositiveButton(android.R.string.ok, null).create()
                            closeDialog = { preview.dismiss() }
                            preview.setOnDismissListener { stop() }
                            preview.show()
                        }
                    }.create()
                closeDialog = { confirm.dismiss() }
                confirm.setOnCancelListener { stop() }
                confirm.show()
            }
            if (offlineOnly) {
                showConfirmation(0)
                return@launch
            }
            val choose = AlertDialog.Builder(activity).setTitle(R.string.translation_choose_account)
                .setItems(labels.toTypedArray()) { _, index -> showConfirmation(index) }
                .setNegativeButton(R.string.cancel) { _, _ -> stop() }.create()
            closeDialog = { choose.dismiss() }
            choose.setOnCancelListener { stop() }
            choose.show()
        }
    }

    private fun translationRepository(context: Context): TranslationRepository =
        repository ?: TranslationRepository(
            KoogTranslationProvider(AndroidTranslationSecretStore(context), capabilities),
            BoundedTranslationCache(),
        ).also { repository = it }

    private val IMAGE_TAG = Regex("<img\\b[^>]*>", RegexOption.IGNORE_CASE)

    private const val MAX_README_BYTES = 192_000L
}
