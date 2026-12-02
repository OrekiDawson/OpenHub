package com.thirtydegreesray.openhub.util

import android.app.Activity
import androidx.annotation.VisibleForTesting
import com.thirtydegreesray.openhub.AppConfig
import com.thirtydegreesray.openhub.BuildConfig
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.http.GitHubApi
import com.thirtydegreesray.openhub.http.ReleaseService
import com.thirtydegreesray.openhub.mvp.model.Release
import com.thirtydegreesray.openhub.mvp.model.ReleaseAsset
import com.thirtydegreesray.openhub.ui.widget.ScreenDialog
import com.thirtydegreesray.openhub.util.richtext.RichText
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.schedulers.Schedulers
import android.widget.ScrollView
import android.widget.TextView
import java.io.IOException
import java.util.Locale

/** 本分支发行更新器：只查询 OrekiDawson/OpenHub 的公开 Release。 */
object AppUpdater {
    const val OWNER = "OrekiDawson"
    const val REPO = "OpenHub"

    const val PREF_ENABLED = "checkUpdates"
    const val PREF_CHECK_NOW = "checkUpdatesNow"
    private const val PREF_SKIPPED = "updateSkippedVersion"
    private const val PREF_LAST_CHECK = "updateLastCheck"
    private const val CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000

    @JvmStatic
    fun isEnabled(): Boolean = PrefUtils.getDefaultSp().getBoolean(PREF_ENABLED, true)

    @JvmStatic
    fun currentVersion(): String = BuildConfig.VERSION_NAME

    /** 启动时静默检查；启用更新检查且间隔已过时才发请求。 */
    @JvmStatic
    fun checkOnStart(activity: Activity) {
        if (!isEnabled()) return
        val preferences = PrefUtils.getDefaultSp()
        if (System.currentTimeMillis() - preferences.getLong(PREF_LAST_CHECK, 0) < CHECK_INTERVAL_MS) return
        check(activity, false)
    }

    /** manual 为 true 时显示检查进度及最新版本提示，并忽略已跳过版本。 */
    @JvmStatic
    fun check(activity: Activity, manual: Boolean) {
        if (manual) Toasts.info(activity, activity.getString(R.string.update_checking)).show()
        Single.fromCallable<Release> {
            GitHubApi.call(GitHubApi.service(ReleaseService::class.java)
                .getLatestRelease(true, OWNER, REPO))
                ?: throw IOException("GitHub Release API returned an empty response body")
        }
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe({ release ->
                PrefUtils.getDefaultSp().edit()
                    .putLong(PREF_LAST_CHECK, System.currentTimeMillis()).apply()
                if (activity.isFinishing || activity.isDestroyed) return@subscribe
                onLatest(activity, release, manual)
            }, { error ->
                if (manual && !activity.isFinishing) {
                    Toasts.error(activity, activity.getString(
                        R.string.update_check_failed, ErrorTexts.of(error)
                    )).show()
                }
            })
    }

    private fun onLatest(activity: Activity, release: Release, manual: Boolean) {
        val latest = versionOf(release.getTagName())
        val current = currentVersion()
        if (compare(latest, current) <= 0) {
            if (manual) Toasts.success(
                activity, activity.getString(R.string.update_up_to_date, current)
            ).show()
            return
        }
        val skipped = PrefUtils.getDefaultSp().getString(PREF_SKIPPED, null)
        if (!manual && latest == skipped) return
        showDialog(activity, release, latest, current)
    }

    private fun showDialog(activity: Activity, release: Release, latest: String, current: String) {
        val notes = TextView(activity)
        val padding = activity.resources.getDimensionPixelSize(R.dimen.spacing_x_large)
        notes.setPadding(padding, padding / 2, padding, 0)
        notes.setTextIsSelectable(true)
        val body = if (StringUtils.isBlank(release.getBodyHtml())) {
            if (StringUtils.isBlank(release.getBody())) ""
            else MarkdownHtml.renderComment(release.getBody().trim())
        } else release.getBodyHtml()
        val html = MarkdownHtml.renderComment(
            activity.getString(R.string.update_message, latest, current)
        ) + body
        RichText.show(notes, html, null)
        val scroll = ScrollView(activity).apply { addView(notes) }
        val apk = findApk(release)
        ScreenDialog.Builder(activity)
            .setTitle(R.string.update_title)
            .setView(scroll)
            .setPositiveButton(if (apk != null) R.string.update_download else R.string.update_open_release) { _, _ ->
                if (apk != null) {
                    AppOpener.startDownload(activity, apk.getDownloadUrl(), apk.getName(), apk.getDigest())
                    Toasts.info(activity, activity.getString(R.string.update_downloading)).show()
                } else {
                    AppOpener.openInCustomTabsOrBrowser(activity, releaseUrl(release))
                }
            }
            .setNeutralButton(R.string.update_skip) { _, _ ->
                PrefUtils.getDefaultSp().edit().putString(PREF_SKIPPED, latest).apply()
            }
            .setNegativeButton(R.string.update_later, null)
            .show()
    }

    private fun findApk(release: Release): ReleaseAsset? = release.getAssets()?.firstOrNull { asset ->
        asset.getName()?.lowercase(Locale.ROOT)?.endsWith(".apk") == true &&
            asset.getState() == "uploaded"
    }

    private fun releaseUrl(release: Release): String = release.getHtmlUrl()
        .takeUnless { StringUtils.isBlank(it) }
        ?: "${AppConfig.OPENHUB_HOME}/releases/latest"

    private fun versionOf(tag: String?): String {
        val value = tag?.trim().orEmpty()
        return if (value.startsWith("v", true)) value.substring(1) else value
    }

    /** SemVer 兼容排序：正式版高于同核心版本预发行版，预发行标识按段比较。 */
    @JvmStatic
    @VisibleForTesting
    fun compare(a: String, b: String): Int {
        val left = splitSuffix(a)
        val right = splitSuffix(b)
        val coreOrder = compareParts(left.first.split("."), right.first.split("."), padWithZero = true)
        if (coreOrder != 0) return coreOrder
        val leftSuffix = left.second
        val rightSuffix = right.second
        if (leftSuffix == null) return if (rightSuffix == null) 0 else 1
        if (rightSuffix == null) return -1
        return compareParts(leftSuffix.split(Regex("[.-]")), rightSuffix.split(Regex("[.-]")), padWithZero = false)
    }

    private fun splitSuffix(version: String): Pair<String, String?> {
        val withoutBuild = version.substringBefore('+')
        val dash = withoutBuild.indexOf('-')
        return if (dash < 0) withoutBuild to null
        else withoutBuild.substring(0, dash) to withoutBuild.substring(dash + 1)
    }

    private fun compareParts(a: List<String>, b: List<String>, padWithZero: Boolean): Int {
        val count = maxOf(a.size, b.size)
        for (index in 0 until count) {
            if (!padWithZero && (index >= a.size || index >= b.size)) {
                return a.size.compareTo(b.size)
            }
            val left = a.getOrElse(index) { "0" }
            val right = b.getOrElse(index) { "0" }
            val leftNumber = left.toLongOrNull()
            val rightNumber = right.toLongOrNull()
            val order = when {
                leftNumber != null && rightNumber != null -> leftNumber.compareTo(rightNumber)
                leftNumber != null -> -1
                rightNumber != null -> 1
                else -> left.compareTo(right)
            }
            if (order != 0) return order
        }
        return 0
    }
}
