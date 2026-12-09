package com.thirtydegreesray.openhub.translation

import android.app.Activity
import android.content.Context
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.http.GitDataService
import com.thirtydegreesray.openhub.http.GitHubApi
import com.thirtydegreesray.openhub.util.GitHubLinks
import com.thirtydegreesray.openhub.util.MarkdownHtml
import com.thirtydegreesray.openhub.ui.widget.webview.CodeWebView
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
        val reviewSections: Boolean = false,
    )

    data class Section(val label: String, val markdown: String)

    @JvmStatic
    fun chooseDiscussionSections(
        activity: Activity,
        page: LifecycleOwner,
        contentScope: String,
        sections: List<Section>,
        isCurrent: BooleanSupplier,
    ) {
        val owner = TranslationSession.currentOwner() ?: return
        if (!isCurrent.asBoolean || sections.isEmpty() || activity.isFinishing || activity.isDestroyed ||
            page.lifecycle.currentState == Lifecycle.State.DESTROYED) return
        val checked = BooleanArray(sections.size)
        val numberedSections = sections.mapIndexed { index, section ->
            section.copy(label = "${index + 1}. ${section.label}")
        }
        val labels = numberedSections.map { section ->
            "${section.label}\n${section.markdown.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty().take(100)}"
        }
        val chooser = AlertDialog.Builder(activity)
            .setTitle(R.string.translation_batch_choose)
            .setMultiChoiceItems(labels.toTypedArray(), checked) { dialog, index, selected ->
                val alert = dialog as AlertDialog
                checked[index] = selected
                if (selected && checked.count { it } > MAX_DISCUSSION_SECTIONS) {
                    checked[index] = false
                    alert.listView.setItemChecked(index, false)
                    Toast.makeText(activity, activity.getString(R.string.translation_batch_limit, MAX_DISCUSSION_SECTIONS),
                        Toast.LENGTH_SHORT).show()
                }
                alert.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = checked.any { it }
            }
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.translation_batch_continue) { _, _ ->
                val selected = numberedSections.filterIndexed { index, _ -> checked[index] }
                fun current() = isCurrent.asBoolean && TranslationSession.currentOwner() == owner
                if (selected.isNotEmpty() && current()) {
                    showSections(activity, page, contentScope, ::current,
                        Confirmation(R.string.translation_batch_offline_confirmation,
                            R.string.translation_batch_google_confirmation, R.string.translation_batch_cloud_confirmation,
                            R.string.translation_batch_choose, reviewSections = true),
                    ) { selected }
                }
            }.create()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY) chooser.dismiss()
        }
        chooser.setOnShowListener { chooser.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false }
        chooser.setOnDismissListener { page.lifecycle.removeObserver(observer) }
        page.lifecycle.addObserver(observer)
        chooser.show()
    }

    @JvmStatic
    fun showSelection(
        activity: Activity,
        page: LifecycleOwner,
        webView: CodeWebView,
        isCurrent: BooleanSupplier,
    ) {
        val owner = TranslationSession.currentOwner() ?: return
        webView.translateSelection { selection, documentCurrent ->
            show(activity, page, "markdown-selection",
                { isCurrent.asBoolean && documentCurrent.asBoolean && TranslationSession.currentOwner() == owner },
                Confirmation(R.string.translation_selection_offline_confirmation,
                    R.string.translation_selection_google_confirmation, R.string.translation_selection_cloud_confirmation,
                    R.string.translation_select_text),
                plainText = true,
            ) { selection }
        }
    }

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
        forceRefresh: Boolean = false,
        dismissPreviousPreview: () -> Unit = {},
        loadMarkdown: suspend () -> String,
    ) = showSections(activity, page, contentScope, isCurrent, confirmation, renderHtml, plainText, forceRefresh,
        dismissPreviousPreview) { listOf(Section("", loadMarkdown())) }

    private fun showSections(
        activity: Activity,
        page: LifecycleOwner,
        contentScope: String,
        isCurrent: BooleanSupplier,
        confirmation: Confirmation,
        renderHtml: ((String) -> String)? = null,
        plainText: Boolean = false,
        forceRefresh: Boolean = false,
        dismissPreviousPreview: () -> Unit = {},
        loadSections: suspend () -> List<Section>,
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
            val sections: List<Section>
            val documents = try {
                if (!current()) throw CancellationException()
                sections = loadSections()
                if (!current()) {
                    loading.dismiss()
                    stop()
                    return@launch
                }
                if (sections.isEmpty() || sections.size > MAX_DISCUSSION_SECTIONS ||
                    sections.sumOf { it.markdown.length.toLong() } > ProtectedMarkdown.MAX_SOURCE_LENGTH) {
                    loading.dismiss()
                    Toast.makeText(activity, R.string.translation_markdown_too_long, Toast.LENGTH_LONG).show()
                    stop()
                    return@launch
                }
                withContext(Dispatchers.Default) {
                    sections.map { section ->
                        if (plainText) ProtectedMarkdown.createPlainText(section.markdown)
                        else ProtectedMarkdown.create(section.markdown, allowEmpty = confirmation.reviewSections)
                    }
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
            if (documents.all { it.fragments.isEmpty() }) {
                loading.dismiss()
                if (current()) Toast.makeText(activity, R.string.translation_batch_no_prose, Toast.LENGTH_LONG).show()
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
                val target = RepositoryDescriptionTranslation.targetLanguage(activity)
                if (offline && !OfflineTranslation.supportsTarget(target)) {
                    val notice = AlertDialog.Builder(activity).setTitle(R.string.translation_offline_engine)
                        .setMessage(R.string.translation_offline_target_unsupported)
                        .setPositiveButton(android.R.string.ok, null).create()
                    closeDialog = { notice.dismiss() }
                    notice.setOnDismissListener { stop() }
                    notice.show()
                    return
                }
                val account = accountList.getOrNull(index - 2)
                val message = when {
                    offline -> activity.getString(confirmation.offline)
                    account == null -> activity.getString(requireNotNull(confirmation.google))
                    else -> activity.getString(requireNotNull(confirmation.cloud), account.baseUrl)
                }
                // 在线发送前展示完整选区，便于核对同一作者的相似回复。
                val reviewMessage = if (confirmation.reviewSections && !offline) {
                    sections.joinToString("\n\n", prefix = message + "\n\n") { it.format(it.markdown) }
                } else message
                val confirm = AlertDialog.Builder(activity).setTitle(confirmation.title)
                    .setMessage(reviewMessage)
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
                            val usage = account?.let { TranslationUsage() }
                            val result = try {
                                withContext(if (usage == null) Dispatchers.Default else Dispatchers.Default + usage) {
                                    val onlineTranslations = if (offline) null
                                    else ProtectedMarkdown.batches(documents).flatMap { batch ->
                                        if (!withContext(Dispatchers.Main) { current() }) throw CancellationException()
                                        val translated = if (account == null) {
                                            withContext(Dispatchers.Main) { google.translate(batch.text, target, ::current) }
                                        } else {
                                            withContext(Dispatchers.IO) {
                                                store.requireCurrent(account)
                                            }
                                            if (!withContext(Dispatchers.Main) { current() }) throw CancellationException()
                                            val source = TranslationSource(owner, contentScope, TranslationVisibility.UNKNOWN)
                                            val consent = PrivateContentConsent(owner, account.id, account.providerId,
                                                account.serviceRegionId, account.baseUrl, account.configVersion)
                                            val client = withContext(Dispatchers.Main) { translationRepository(app) }
                                            withContext(TranslationSendGuard {
                                                withContext(Dispatchers.IO) {
                                                    store.requireCurrent(account)
                                                }
                                                withContext(Dispatchers.Main) {
                                                    if (!current()) throw CancellationException()
                                                }
                                            }) {
                                                client.translate(TranslationRequest(account, batch.text, null, target, 4096,
                                                    source, consent), forceRefresh) { result ->
                                                    // 标记损坏的响应需要用户重试，不能当作可复用译文。
                                                    batch.unpack(result.text)
                                                }.text
                                            }
                                        }
                                        batch.unpack(translated)
                                    }.iterator()
                                    val translatedSections = documents.map { document ->
                                        val fragments = document.fragments
                                        val translations = when {
                                            fragments.isEmpty() -> emptyList()
                                            onlineTranslations != null -> List(fragments.size) { onlineTranslations.next() }
                                            else -> OfflineTranslation.translateFragments(
                                                fragments.joinToString(" ").take(2_000), fragments, target,
                                                OfflineTranslation.downloadConditions(app),
                                            ) { withContext(Dispatchers.Main) { current() } }
                                        }
                                        if (plainText) document.restorePlainText(translations)
                                        else document.restore(translations)
                                    }
                                    val text = sections.zip(translatedSections).joinToString("\n\n") { (section, translation) ->
                                        section.format(translation)
                                    }
                                    val original = sections.joinToString("\n\n") { it.format(it.markdown) }
                                    Triple(original, text, renderHtml?.let { it(original) to it(text) })
                                }
                            } catch (cancelled: CancellationException) {
                                stop()
                                throw cancelled
                            } catch (failure: Exception) {
                                if (current()) Toast.makeText(activity,
                                    if (failure is GoogleWebRateLimitException) R.string.translation_google_web_rate_limited
                                    else if (failure is TranslationTimeoutException) R.string.translation_cloud_timeout
                                    else if (failure is TranslationOutputLimitException) R.string.translation_cloud_output_limit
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
                            val (original, text, html) = result
                            dismissPreviousPreview()
                            val preview = TranslationPreview.create(activity, original, text, html?.first, html?.second,
                                singleEngine = offlineOnly,
                                usage = usage,
                                onRetry = { dismissPrevious ->
                                    if (current()) showSections(activity, page, contentScope, isCurrent, confirmation, renderHtml,
                                        plainText, forceRefresh = true, dismissPreviousPreview = dismissPrevious) { sections }
                                },
                                onDismiss = ::stop)
                            closeDialog = { preview.dismiss() }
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

    private fun Section.format(text: String): String = if (label.isEmpty()) text else "$label\n$text"

    private const val MAX_DISCUSSION_SECTIONS = 10
    private const val MAX_README_BYTES = 192_000L
}
