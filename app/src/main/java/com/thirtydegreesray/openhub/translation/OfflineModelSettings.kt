package com.thirtydegreesray.openhub.translation

import android.app.Activity
import android.os.StatFs
import android.text.format.Formatter
import android.widget.Toast
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.ui.widget.ScreenDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.coroutineContext

/** 管理 ML Kit 下载模型；文件大小由系统管理，不推算单个模型占用。 */
object OfflineModelSettings {
    @JvmStatic
    fun show(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val progress = ScreenDialog.Builder(activity).setMessage(R.string.translation_offline_models_loading)
            .setNegativeButton(R.string.cancel, null).create()
        progress.setOnDismissListener { scope.cancel() }
        progress.show()
        scope.launch {
            val downloaded = withContext(Dispatchers.IO) {
                runCatching { RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel::class.java).awaitMlKit() }
            }
            coroutineContext.ensureActive()
            if (!progress.isShowing || activity.isFinishing || activity.isDestroyed) {
                progress.dismiss()
                scope.cancel()
                return@launch
            }
            progress.setOnDismissListener(null)
            progress.dismiss()
            val models = downloaded.getOrElse {
                Toast.makeText(activity, R.string.translation_offline_models_error, Toast.LENGTH_LONG).show()
                scope.cancel()
                return@launch
            }
            val availableBytes = StatFs(activity.filesDir.absolutePath).availableBytes
            val summary = activity.getString(R.string.translation_offline_models_count, models.size,
                Formatter.formatFileSize(activity, availableBytes))
            val downloadedCodes = models.mapTo(mutableSetOf()) { it.language }
            val languages = TranslateLanguage.getAllLanguages().sortedWith(
                compareByDescending<String> { it in downloadedCodes }.thenBy {
                    Locale.forLanguageTag(it).getDisplayName(activity.resources.configuration.locales[0]).lowercase()
                },
            )
            val labels = languages.map { code ->
                val name = Locale.forLanguageTag(code).getDisplayName(activity.resources.configuration.locales[0])
                val state = activity.getString(if (code in downloadedCodes) R.string.translation_offline_downloaded else R.string.translation_offline_not_downloaded)
                "$name ($code) · $state"
            }
            val dialog = ScreenDialog.Builder(activity).setTitle("${activity.getString(R.string.translation_offline_models)}\n$summary")
                .setItems(labels.toTypedArray()) { _, index ->
                    val language = languages[index]
                    confirm(activity, language, language in downloadedCodes, scope)
                }.setNegativeButton(R.string.cancel, null).create()
            dialog.setOnCancelListener { scope.cancel() }
            dialog.show()
        }
    }

    private fun confirm(activity: Activity, language: String, downloaded: Boolean, scope: CoroutineScope) {
        val name = Locale.forLanguageTag(language).getDisplayName(activity.resources.configuration.locales[0])
        val action = if (downloaded) R.string.translation_delete else R.string.translation_offline_download
        val message = activity.getString(if (downloaded) R.string.translation_offline_delete_confirm else R.string.translation_offline_download_confirm, name)
        val dialog = ScreenDialog.Builder(activity).setMessage(message)
            .setNegativeButton(R.string.cancel) { _, _ -> scope.cancel() }
            .setPositiveButton(action) { _, _ ->
                if (activity.isFinishing || activity.isDestroyed) { scope.cancel(); return@setPositiveButton }
                val conditions = OfflineTranslation.downloadConditions(activity.applicationContext)
                val progress = ScreenDialog.Builder(activity).setMessage(R.string.translation_offline_operation_running)
                    .setNegativeButton(R.string.close, null).create()
                progress.setOnDismissListener { scope.cancel() }
                progress.show()
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val manager = RemoteModelManager.getInstance()
                            val model = TranslateRemoteModel.Builder(language).build()
                            if (downloaded) manager.deleteDownloadedModel(model).awaitMlKit()
                            else manager.download(model, conditions).awaitMlKit()
                        }
                    }
                    coroutineContext.ensureActive()
                    if (!progress.isShowing || activity.isFinishing || activity.isDestroyed) {
                        progress.dismiss()
                        scope.cancel()
                        return@launch
                    }
                    progress.setOnDismissListener(null)
                    progress.dismiss()
                    scope.cancel()
                    if (result.isSuccess) show(activity)
                    else Toast.makeText(activity, R.string.translation_offline_models_error, Toast.LENGTH_LONG).show()
                }
            }.create()
        dialog.setOnCancelListener { scope.cancel() }
        dialog.show()
    }
}
