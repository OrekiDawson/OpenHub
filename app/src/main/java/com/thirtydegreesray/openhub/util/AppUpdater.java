package com.thirtydegreesray.openhub.util;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.content.SharedPreferences;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AlertDialog;

import com.thirtydegreesray.openhub.AppConfig;
import com.thirtydegreesray.openhub.BuildConfig;
import com.thirtydegreesray.openhub.R;
import com.thirtydegreesray.openhub.ui.widget.ScreenDialog;
import com.thirtydegreesray.openhub.util.richtext.RichText;
import com.thirtydegreesray.openhub.http.GitHubApi;
import com.thirtydegreesray.openhub.http.ReleaseService;
import com.thirtydegreesray.openhub.mvp.model.Release;
import com.thirtydegreesray.openhub.mvp.model.ReleaseAsset;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** 检查本项目的正式发行，按当前发行变体提供可校验的 APK。 */
public final class AppUpdater {

    public static final String OWNER = "OrekiDawson";
    public static final String REPO = "OpenHub";

    /** SwitchPreference key in settings.xml */
    public static final String PREF_ENABLED = "checkUpdates";
    /** Preference key in settings.xml */
    public static final String PREF_CHECK_NOW = "checkUpdatesNow";
    private static final String PREF_SKIPPED = "updateSkippedVersion." + OWNER + "/" + REPO;
    private static final String PREF_LAST_CHECK = "updateLastCheck." + OWNER + "/" + REPO;
    private static final String PREF_DOWNLOAD = "updateVerifiedDownload." + OWNER + "/" + REPO;

    private static final long CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000;
    private static final Pattern STABLE_VERSION = Pattern.compile(
            "[vV]?[0-9]+\\.[0-9]+\\.[0-9]+(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?");

    private AppUpdater() {
    }

    public static boolean isEnabled() {
        return PrefUtils.getDefaultSp().getBoolean(PREF_ENABLED, true);
    }

    @NonNull
    public static String currentVersion() {
        return BuildConfig.VERSION_NAME;
    }

    /** Quiet check at app start: only when enabled and not checked recently. */
    public static void checkOnStart(@NonNull Activity activity) {
        if (!isEnabled()) return;
        SharedPreferences sp = PrefUtils.getDefaultSp();
        long now = System.currentTimeMillis();
        if (now - sp.getLong(PREF_LAST_CHECK, 0) < CHECK_INTERVAL_MS) return;
        check(activity, false);
    }

    /**
     * @param manual from Settings: also says "up to date", and ignores "Skip this version"
     */
    public static void check(@NonNull Activity activity, boolean manual) {
        if (manual) Toasts.info(activity, activity.getString(R.string.update_checking)).show();
        Single.fromCallable(() -> GitHubApi.call(GitHubApi.service(ReleaseService.class)
                        .getLatestRelease(true, OWNER, REPO)))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(release -> {
                    PrefUtils.getDefaultSp().edit().putLong(PREF_LAST_CHECK, System.currentTimeMillis()).apply();
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    onLatest(activity, release, manual);
                }, error -> {
                    if (manual && !activity.isFinishing()) {
                        Toasts.error(activity, activity.getString(R.string.update_check_failed,
                                ErrorTexts.of(error))).show();
                    }
                });
    }

    private static void onLatest(@NonNull Activity activity, @NonNull Release release, boolean manual) {
        if (!isStableRelease(release)) {
            if (manual) new ScreenDialog.Builder(activity)
                    .setMessage(R.string.update_invalid_release)
                    .setPositiveButton(R.string.update_open_release,
                            (dialog, which) -> AppOpener.openInCustomTabsOrBrowser(activity, releaseUrl(release)))
                    .setNegativeButton(R.string.cancel, null).show();
            return;
        }
        String latest = versionOf(release.getTagName());
        String current = currentVersion();
        if (compare(latest, current) <= 0) {
            if (manual) {
                Toasts.success(activity, activity.getString(R.string.update_up_to_date, current)).show();
            }
            return;
        }
        String skipped = PrefUtils.getDefaultSp().getString(PREF_SKIPPED, null);
        if (!manual && latest.equals(skipped)) return;
        showDialog(activity, release, latest, current);
    }

    private static void showDialog(@NonNull Activity activity, @NonNull Release release,
                                   @NonNull String latest, @NonNull String current) {
        TextView notes = new TextView(activity);
        int pad = activity.getResources().getDimensionPixelSize(R.dimen.spacing_x_large);
        notes.setPadding(pad, pad / 2, pad, 0);
        notes.setTextIsSelectable(true);
        String body = StringUtils.isBlank(release.getBodyHtml())
                ? (StringUtils.isBlank(release.getBody()) ? "" : MarkdownHtml.renderComment(release.getBody().trim()))
                : release.getBodyHtml();
        String html = MarkdownHtml.renderComment(activity.getString(R.string.update_message, latest, current)) + body;
        RichText.show(notes, html, null);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(notes);

        final ReleaseAsset apk = findApk(release, BuildConfig.FLAVOR);
        final Uri downloaded = apk == null ? null : verifiedDownload(apk.getDownloadUrl());
        int action = apk == null ? R.string.update_open_release : downloaded != null ? R.string.install : R.string.update_download;
        new ScreenDialog.Builder(activity)
                .setTitle(R.string.update_title)
                .setView(scroll)
                .setPositiveButton(action, (d, w) -> {
                    if (apk == null) AppOpener.openInCustomTabsOrBrowser(activity, releaseUrl(release));
                    else if (downloaded != null) installOrDownload(activity, apk, downloaded);
                    else download(activity, apk);
                })
                .setNeutralButton(R.string.update_skip, (d, w) -> PrefUtils.getDefaultSp().edit()
                        .putString(PREF_SKIPPED, latest).apply())
                .setNegativeButton(R.string.update_later, null)
                .show();
    }

    public static void recordVerifiedDownload(@NonNull String url, @NonNull Uri uri) {
        PrefUtils.getDefaultSp().edit().putString(PREF_DOWNLOAD, url + "\n" + uri).apply();
    }

    @Nullable
    private static Uri verifiedDownload(@NonNull String url) {
        String saved = PrefUtils.getDefaultSp().getString(PREF_DOWNLOAD, "");
        String prefix = url + "\n";
        if (!saved.startsWith(prefix)) return null;
        Uri uri = Uri.parse(saved.substring(prefix.length()));
        return "content".equals(uri.getScheme()) ? uri : null;
    }

    private static void download(@NonNull Activity activity, @NonNull ReleaseAsset apk) {
        AppOpener.startVerifiedDownload(activity, apk.getDownloadUrl(), apk.getName(), apk.getDigest());
        Toasts.info(activity, activity.getString(R.string.update_downloading)).show();
    }

    private static void installOrDownload(@NonNull Activity activity, @NonNull ReleaseAsset apk, @NonNull Uri uri) {
        Single.fromCallable(() -> {
            try (InputStream input = activity.getContentResolver().openInputStream(uri)) {
                return input != null && Checksums.sha256(input).equals(Checksums.sha256Of(apk.getDigest()));
            } catch (IOException | SecurityException ignored) {
                return false;
            }
        }).subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread()).subscribe(verified -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            if (!verified) {
                download(activity, apk);
                return;
            }
            Intent install = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try {
                activity.startActivity(install);
            } catch (ActivityNotFoundException | SecurityException ignored) {
                Toasts.error(activity, activity.getString(R.string.invalid_url)).show();
            }
        }, error -> {
            if (!activity.isFinishing() && !activity.isDestroyed()) {
                Toasts.error(activity, activity.getString(R.string.download_failed)).show();
            }
        });
    }

    private static boolean isStableRelease(@NonNull Release release) {
        return !release.isDraft() && !release.isPreRelease() && release.getTagName() != null
                && STABLE_VERSION.matcher(release.getTagName()).matches();
    }

    @Nullable
    @VisibleForTesting
    static ReleaseAsset findApk(@NonNull Release release, @NonNull String flavor) {
        if (!isStableRelease(release) || release.getAssets() == null) return null;
        String expectedName = switch (flavor) {
            case "normal" -> "app-normal-release.apk";
            case "fullName" -> "app-fullName-release.apk";
            default -> null;
        };
        if (expectedName == null) return null;
        List<String> expectedPath = List.of(OWNER, REPO, "releases", "download", release.getTagName(), expectedName);
        for (ReleaseAsset asset : release.getAssets()) {
            if (asset == null || !expectedName.equals(asset.getName()) || !"uploaded".equals(asset.getState())
                    || Checksums.sha256Of(asset.getDigest()) == null || asset.getDownloadUrl() == null) continue;
            HttpUrl url = HttpUrl.parse(asset.getDownloadUrl());
            if (url != null && url.isHttps() && url.host().equals("github.com") && url.port() == 443
                    && url.username().isEmpty() && url.password().isEmpty() && url.query() == null && url.fragment() == null
                    && url.pathSegments().equals(expectedPath)) {
                return asset;
            }
        }
        return null;
    }

    @NonNull
    private static String releaseUrl(@NonNull Release release) {
        String releases = AppConfig.GITHUB_BASE_URL + OWNER + "/" + REPO + "/releases";
        if (!isStableRelease(release)) return releases + "/latest";
        return HttpUrl.get(releases).newBuilder().addPathSegment("tag").addPathSegment(release.getTagName())
                .build().toString();
    }

    // ---------------------------------------------------------------------------------
    // Versions: "v3.4.0" / "3.4.0" / "3.4.1-tears.2"
    // ---------------------------------------------------------------------------------

    @NonNull
    static String versionOf(@Nullable String tag) {
        if (tag == null) return "";
        String t = tag.trim();
        if (t.startsWith("v") || t.startsWith("V")) t = t.substring(1);
        return t;
    }

    /**
     * Semantic-version order: numbers first; with equal numbers a version without a
     * suffix (a release) is newer than one with a suffix (a test build of it), and
     * suffixes compare part by part, numerically where both parts are numbers.
     */
    @VisibleForTesting
    static int compare(@NonNull String a, @NonNull String b) {
        String[] pa = splitSuffix(a);
        String[] pb = splitSuffix(b);
        int numbers = compareParts(pa[0].split("\\."), pb[0].split("\\."), true);
        if (numbers != 0) return numbers;
        if (pa[1] == null && pb[1] == null) return 0;
        if (pa[1] == null) return 1;
        if (pb[1] == null) return -1;
        return compareParts(pa[1].split("[.-]"), pb[1].split("[.-]"), false);
    }

    @NonNull
    private static String[] splitSuffix(@NonNull String version) {
        String v = version.split("\\+")[0];
        int dash = v.indexOf('-');
        return dash < 0 ? new String[]{v, null} : new String[]{v.substring(0, dash), v.substring(dash + 1)};
    }

    private static int compareParts(@NonNull String[] a, @NonNull String[] b, boolean padWithZero) {
        int n = Math.max(a.length, b.length);
        for (int i = 0; i < n; i++) {
            if (!padWithZero && (i >= a.length || i >= b.length)) return Integer.compare(a.length, b.length);
            String x = i < a.length ? a[i] : "0";
            String y = i < b.length ? b[i] : "0";
            Long nx = number(x);
            Long ny = number(y);
            int c;
            if (nx != null && ny != null) c = Long.compare(nx, ny);
            else if (nx != null) c = -1;
            else if (ny != null) c = 1;
            else c = x.compareTo(y);
            if (c != 0) return c;
        }
        return 0;
    }

    @Nullable
    private static Long number(@NonNull String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
