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
import java.math.BigInteger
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
                ?: throw IOException(activity.getString(R.string.update_response_empty))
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

    /** 按 SemVer 2.0.0 优先级比较；无效版本不触发自动更新提示。 */
    @JvmStatic
    @VisibleForTesting
    fun compare(a: String, b: String): Int {
        val left = parseSemVer(a) ?: return 0
        val right = parseSemVer(b) ?: return 0
        for (index in left.core.indices) {
            val order = left.core[index].compareTo(right.core[index])
            if (order != 0) return order
        }
        if (left.prerelease == null) return if (right.prerelease == null) 0 else 1
        if (right.prerelease == null) return -1
        for (index in 0 until minOf(left.prerelease.size, right.prerelease.size)) {
            val leftIdentifier = left.prerelease[index]
            val rightIdentifier = right.prerelease[index]
            val leftNumeric = leftIdentifier.toBigIntegerOrNull()
            val rightNumeric = rightIdentifier.toBigIntegerOrNull()
            val order = when {
                leftNumeric != null && rightNumeric != null -> leftNumeric.compareTo(rightNumeric)
                leftNumeric != null -> -1
                rightNumeric != null -> 1
                else -> leftIdentifier.compareTo(rightIdentifier)
            }
            if (order != 0) return order
        }
        return left.prerelease.size.compareTo(right.prerelease.size)
    }

    private data class SemVer(val core: List<BigInteger>, val prerelease: List<String>?)

    private fun parseSemVer(version: String): SemVer? {
        val match = SEMVER.matchEntire(version) ?: return null
        val prerelease = match.groups[4]?.value?.split('.')
        if (prerelease?.any { it.isNumericIdentifier() && it.length > 1 && it.startsWith('0') } == true) {
            return null
        }
        return SemVer(
            core = (1..3).map { BigInteger(match.groupValues[it]) },
            prerelease = prerelease
        )
    }

    private fun String.isNumericIdentifier(): Boolean = isNotEmpty() && all { it in '0'..'9' }

    private val SEMVER = Regex(
        "^(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)" +
            "(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?" +
            "(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?$"
    )
}
