package com.thirtydegreesray.openhub.util;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AlertDialog;

import com.thirtydegreesray.openhub.AppConfig;
import com.thirtydegreesray.openhub.BuildConfig;
import com.thirtydegreesray.openhub.R;
import com.thirtydegreesray.openhub.ui.widget.LoadingDialog;
import com.thirtydegreesray.openhub.ui.widget.ScreenDialog;
import com.thirtydegreesray.openhub.util.richtext.RichText;
import com.thirtydegreesray.openhub.http.GitHubApi;
import com.thirtydegreesray.openhub.http.ReleaseService;
import com.thirtydegreesray.openhub.http.core.AppRetrofit;
import com.thirtydegreesray.openhub.mvp.model.Release;
import com.thirtydegreesray.openhub.mvp.model.ReleaseAsset;
import com.thirtydegreesray.openhub.mvp.model.Repository;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

import okhttp3.HttpUrl;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** 检查本项目的正式发行，按当前发行变体提供可校验的 APK。 */
public final class AppUpdater {

    public static final String OWNER = "OrekiDawson";
    public static final String REPO = "OpenHub";
    private static final String PROJECT_RELEASES = AppConfig.GITHUB_BASE_URL + OWNER + "/" + REPO + "/releases";
    public static final String EXTRA_DOWNLOADED_UPDATE_URL = "downloadedUpdateUrl";
    public static final String EXTRA_DOWNLOADED_UPDATE_DIGEST = "downloadedUpdateDigest";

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
        UpdateDownload pending = manual ? verifiedDownload() : null;
        if (pending != null) showDownloadedUpdate(activity, pending);
        else checkLatest(activity, manual);
    }

    public static void openDownloadedUpdate(@NonNull Activity activity, @NonNull Intent request) {
        UpdateDownload pending = verifiedDownload();
        if (pending == null || !pending.url().equals(request.getStringExtra(EXTRA_DOWNLOADED_UPDATE_URL))
                || !pending.digest().equals(request.getStringExtra(EXTRA_DOWNLOADED_UPDATE_DIGEST))) {
            Toasts.info(activity, activity.getString(R.string.update_download_unavailable)).show();
            activity.finish();
            return;
        }
        new ScreenDialog.Builder(activity).setTitle(R.string.update_title)
                .setMessage(activity.getString(R.string.update_message, versionOf(pending.tag()), currentVersion()))
                .setPositiveButton(R.string.install, (dialog, which) -> install(activity, pending, activity::finish))
                .setNegativeButton(R.string.cancel, (dialog, which) -> activity.finish())
                .setOnCancelListener(dialog -> activity.finish()).show();
    }

    private static void showDownloadedUpdate(@NonNull Activity activity, @NonNull UpdateDownload pending) {
        new ScreenDialog.Builder(activity).setTitle(R.string.update_title)
                .setMessage(activity.getString(R.string.update_message, versionOf(pending.tag()), currentVersion()))
                .setPositiveButton(R.string.install, (dialog, which) -> install(activity, pending))
                .setNeutralButton(R.string.update_check_now, (dialog, which) -> checkLatest(activity, true))
                .setNegativeButton(R.string.cancel, null).show();
    }

    private static void checkLatest(@NonNull Activity activity, boolean manual) {
        if (manual) Toasts.info(activity, activity.getString(R.string.update_checking)).show();
        Single.defer(() -> lookupLatestRelease(AppRetrofit.INSTANCE.getRetrofit(AppConfig.GITHUB_API_BASE_URL, null)
                        .create(ReleaseService.class)))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(release -> {
                    PrefUtils.getDefaultSp().edit().putLong(PREF_LAST_CHECK, System.currentTimeMillis()).apply();
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    if (release.isPresent()) {
                        onLatest(activity, release.get(), manual);
                    } else if (manual) {
                        new ScreenDialog.Builder(activity).setTitle(R.string.about_check_updates)
                                .setMessage(R.string.update_no_stable_release)
                                .setPositiveButton(R.string.update_open_release,
                                        (dialog, which) -> AppOpener.openInCustomTabsOrBrowser(activity, PROJECT_RELEASES))
                                .setNegativeButton(R.string.cancel, null).show();
                    }
                }, error -> {
                    if (manual && !activity.isFinishing() && !activity.isDestroyed()) {
                        Toasts.error(activity, activity.getString(R.string.update_check_failed,
                                ErrorTexts.of(error))).show();
                    }
                });
    }

    @VisibleForTesting
    static Single<Optional<Release>> lookupLatestRelease(@NonNull ReleaseService service) {
        return service.getLatestPublicRelease(OWNER, REPO).firstOrError().flatMap(response -> {
            if (response.code() != 404) {
                if (!response.isSuccessful()) {
                    return Single.error(new GitHubApi.ApiException(response.code(), GitHubApi.errorMessage(response)));
                }
                Release release = response.body();
                if (release == null) return Single.error(new IOException("HTTP " + response.code()));
                return Single.just(Optional.of(release));
            }

            // GitHub 的 404 也可能表示仓库不可见，只有公开源仍可访问才算暂无正式发行。
            if (response.errorBody() != null) response.errorBody().close();
            return service.getPublicReleaseRepository(OWNER, REPO).firstOrError().map(repositoryResponse -> {
                if (!repositoryResponse.isSuccessful()) {
                    throw new GitHubApi.ApiException(repositoryResponse.code(), GitHubApi.errorMessage(repositoryResponse));
                }
                Repository repository = repositoryResponse.body();
                if (repository == null || repository.isRepPrivate()
                        || !(OWNER + "/" + REPO).equalsIgnoreCase(repository.getFullName())) {
                    throw new IOException("HTTP " + response.code());
                }
                return Optional.empty();
            });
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
        UpdateDownload pending = verifiedDownload();
        boolean ready = apk != null && pending != null && pending.url().equals(apk.getDownloadUrl())
                && pending.digest().equals(Checksums.sha256Of(apk.getDigest()));
        int action = apk == null ? R.string.update_open_release : ready ? R.string.install : R.string.update_download;
        new ScreenDialog.Builder(activity)
                .setTitle(R.string.update_title)
                .setView(scroll)
                .setPositiveButton(action, (d, w) -> {
                    if (apk == null) AppOpener.openInCustomTabsOrBrowser(activity, releaseUrl(release));
                    else if (ready) install(activity, pending);
                    else download(activity, apk);
                })
                .setNeutralButton(R.string.update_skip, (d, w) -> PrefUtils.getDefaultSp().edit()
                        .putString(PREF_SKIPPED, latest).apply())
                .setNegativeButton(R.string.update_later, null)
                .show();
    }

    private record UpdateDownload(String url, String tag, String digest, Uri uri, File file) {}

    private enum UpdateVerification { VERIFIED, CHECKSUM_MISMATCH, INCOMPATIBLE_PACKAGE }

    /** 在下载服务替换待安装记录前，检查已核对摘要的临时 APK。 */
    public static boolean isCompatibleDownload(@NonNull PackageManager packages, @NonNull File archive,
                                               @NonNull String url) {
        String tag = assetTag(url, expectedApkName(BuildConfig.FLAVOR));
        return tag != null && compare(versionOf(tag), currentVersion()) > 0
                && passesUpdateIdentityCheck(packages, archive, tag);
    }

    @Nullable
    public static synchronized Uri recordVerifiedDownload(@NonNull String url, @NonNull String digest,
                                                            @NonNull Uri uri) {
        UpdateDownload existing = verifiedDownload();
        UpdateDownload downloaded = readVerifiedDownload(new String[]{url, digest, uri.toString()});
        if (downloaded == null || (existing != null && compare(versionOf(existing.tag()), versionOf(downloaded.tag())) > 0)) {
            return existing == null ? null : existing.uri();
        }
        PrefUtils.getDefaultSp().edit().putString(PREF_DOWNLOAD, String.join("\n", url, digest, uri.toString())).apply();
        return downloaded.uri();
    }

    @Nullable
    private static UpdateDownload verifiedDownload() {
        return readVerifiedDownload(PrefUtils.getDefaultSp().getString(PREF_DOWNLOAD, "").split("\n", -1));
    }

    @Nullable
    private static UpdateDownload readVerifiedDownload(String[] fields) {
        if (fields.length != 3) return null;
        String tag = assetTag(fields[0], expectedApkName(BuildConfig.FLAVOR));
        String digest = Checksums.sha256Of(fields[1]);
        if (tag == null || digest == null || compare(versionOf(tag), currentVersion()) <= 0) return null;
        Uri uri = Uri.parse(fields[2]);
        List<String> path = uri.getPathSegments();
        if (!"content".equals(uri.getScheme()) || !(BuildConfig.APPLICATION_ID + ".fileProvider").equals(uri.getAuthority())
                || path.size() != 2 || !"app_updates".equals(path.get(0)) || !path.get(1).matches("[A-Za-z0-9-]+\\.apk")) {
            return null;
        }
        File local = new File(new File(com.thirtydegreesray.openhub.AppApplication.get().getCacheDir(), "app-updates"), path.get(1));
        return local.isFile() && local.canRead() ? new UpdateDownload(fields[0], tag, digest, uri, local) : null;
    }

    private static void download(@NonNull Activity activity, @NonNull ReleaseAsset apk) {
        try {
            AppOpener.startVerifiedDownload(activity, apk.getDownloadUrl(), apk.getName(), apk.getDigest());
            Toasts.info(activity, activity.getString(R.string.update_downloading)).show();
        } catch (IllegalStateException | SecurityException ignored) {
            Toasts.error(activity, activity.getString(R.string.download_failed)).show();
        }
    }

    private static void install(@NonNull Activity activity, @NonNull UpdateDownload update) {
        install(activity, update, () -> {});
    }

    private static void install(@NonNull Activity activity, @NonNull UpdateDownload update, @NonNull Runnable done) {
        LoadingDialog progress = new LoadingDialog(activity);
        progress.setMessage(activity.getString(R.string.update_verifying_package));
        progress.setButton(DialogInterface.BUTTON_NEGATIVE, activity.getString(R.string.cancel),
                (dialog, which) -> dialog.dismiss());
        progress.setCanceledOnTouchOutside(false);
        progress.show();
        AtomicBoolean cancelled = new AtomicBoolean();
        Disposable verification = Single.fromCallable(() -> {
            try (InputStream input = activity.getContentResolver().openInputStream(update.uri())) {
                if (input == null || !Checksums.sha256(input, cancelled::get).equals(update.digest())) {
                    return UpdateVerification.CHECKSUM_MISMATCH;
                }
            } catch (IOException | SecurityException ignored) {
                return UpdateVerification.CHECKSUM_MISMATCH;
            }
            return passesUpdateIdentityCheck(activity.getPackageManager(), update.file(), update.tag())
                    ? UpdateVerification.VERIFIED : UpdateVerification.INCOMPATIBLE_PACKAGE;
        }).subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread()).subscribe(verificationResult -> {
            if (!progress.isShowing() || activity.isFinishing() || activity.isDestroyed()) return;
            try {
                if (verificationResult != UpdateVerification.VERIFIED) {
                    forgetDownload(update);
                    int message = verificationResult == UpdateVerification.CHECKSUM_MISMATCH
                            ? R.string.update_package_checksum_failed : R.string.update_package_incompatible;
                    Toasts.error(activity, activity.getString(message)).show();
                    return;
                }
                if (SignInWatch.resumedActivity() != activity) return;
                if (!launchCurrentUpdate(activity, update)) {
                    Toasts.info(activity, activity.getString(R.string.update_download_unavailable)).show();
                }
            } catch (ActivityNotFoundException | SecurityException ignored) {
                Toasts.error(activity, activity.getString(R.string.invalid_url)).show();
            } finally {
                progress.dismiss();
            }
        }, error -> {
            if (progress.isShowing() && !activity.isFinishing() && !activity.isDestroyed()) {
                Toasts.error(activity, activity.getString(R.string.download_failed)).show();
                progress.dismiss();
            }
        });
        progress.setOnDismissListener(dialog -> {
            cancelled.set(true);
            verification.dispose();
            done.run();
        });
    }

    // 与下载记录写入和失效共用类锁，校验完成到发出安装请求期间不能替换记录。
    private static synchronized boolean launchCurrentUpdate(Activity activity, UpdateDownload update) {
        if (!update.equals(verifiedDownload())) return false;
        Intent install = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(update.uri(), "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        activity.startActivity(install);
        return true;
    }

    /**
     * 预检发行版本、包身份与证书承继关系。公开 SigningInfo 不提供轮换能力位，
     * 包括保留已安装数据所需的授权，该项由 Android 安装器决定。
     */
    @VisibleForTesting
    @SuppressWarnings("deprecation") // Android 12L 仍需使用 int 参数版本的 PackageManager 接口。
    static boolean passesUpdateIdentityCheck(@NonNull PackageManager packages, @NonNull File archive,
                                              @NonNull String releaseTag) {
        try {
            int flags = PackageManager.GET_SIGNING_CERTIFICATES;
            PackageInfo update = packages.getPackageArchiveInfo(archive.getAbsolutePath(), flags);
            if (update == null || !BuildConfig.APPLICATION_ID.equals(update.packageName)
                    || !versionOf(releaseTag).equals(update.versionName) || update.signingInfo == null) {
                return false;
            }
            PackageInfo installed = packages.getPackageInfo(BuildConfig.APPLICATION_ID, flags);
            SigningInfo current = installed.signingInfo;
            if (current == null || update.getLongVersionCode() < installed.getLongVersionCode()) return false;
            Signature[] currentSigners = current.getApkContentsSigners();
            Signature[] updateSigners = update.signingInfo.getApkContentsSigners();
            if (currentSigners == null || updateSigners == null || currentSigners.length == 0 || updateSigners.length == 0) {
                return false;
            }
            if (current.hasMultipleSigners() || update.signingInfo.hasMultipleSigners()) {
                return new HashSet<>(Arrays.asList(currentSigners)).equals(new HashSet<>(Arrays.asList(updateSigners)));
            }
            if (currentSigners[0].equals(updateSigners[0])) return true;
            Signature[] updateHistory = update.signingInfo.getSigningCertificateHistory();
            return updateHistory != null && Arrays.asList(updateHistory).contains(currentSigners[0]);
        } catch (PackageManager.NameNotFoundException | IllegalArgumentException | SecurityException ignored) {
            return false;
        }
    }

    private static synchronized void forgetDownload(UpdateDownload update) {
        if (update.equals(verifiedDownload())) PrefUtils.getDefaultSp().edit().remove(PREF_DOWNLOAD).apply();
    }

    private static boolean isStableRelease(@NonNull Release release) {
        return !release.isDraft() && !release.isPreRelease() && release.getTagName() != null
                && STABLE_VERSION.matcher(release.getTagName()).matches();
    }

    @Nullable
    @VisibleForTesting
    static ReleaseAsset findApk(@NonNull Release release, @NonNull String flavor) {
        if (!isStableRelease(release) || release.getAssets() == null) return null;
        String expectedName = expectedApkName(flavor);
        if (expectedName == null) return null;
        for (ReleaseAsset asset : release.getAssets()) {
            if (asset == null || !expectedName.equals(asset.getName()) || !"uploaded".equals(asset.getState())
                    || Checksums.sha256Of(asset.getDigest()) == null || asset.getDownloadUrl() == null) continue;
            if (release.getTagName().equals(assetTag(asset.getDownloadUrl(), expectedName))) return asset;
        }
        return null;
    }

    @Nullable
    private static String expectedApkName(String flavor) {
        return switch (flavor) {
            case "normal" -> "app-normal-release.apk";
            case "fullName" -> "app-fullName-release.apk";
            default -> null;
        };
    }

    @Nullable
    private static String assetTag(String address, @Nullable String expectedName) {
        HttpUrl url = HttpUrl.parse(address);
        if (expectedName == null || url == null || !url.isHttps() || !"github.com".equals(url.host())
                || url.port() != 443 || !url.username().isEmpty() || !url.password().isEmpty()
                || url.query() != null || url.fragment() != null) return null;
        List<String> path = url.pathSegments();
        if (path.size() != 6 || !path.subList(0, 4).equals(List.of(OWNER, REPO, "releases", "download"))
                || !expectedName.equals(path.get(5))) return null;
        return STABLE_VERSION.matcher(path.get(4)).matches() ? path.get(4) : null;
    }

    @NonNull
    private static String releaseUrl(@NonNull Release release) {
        if (!isStableRelease(release)) return PROJECT_RELEASES + "/latest";
        return HttpUrl.get(PROJECT_RELEASES).newBuilder().addPathSegment("tag").addPathSegment(release.getTagName())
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
