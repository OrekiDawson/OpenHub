package com.thirtydegreesray.openhub.util;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.core.content.FileProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.thirtydegreesray.openhub.BuildConfig;
import com.thirtydegreesray.openhub.R;
import com.thirtydegreesray.openhub.ui.activity.AboutActivity;
import com.thirtydegreesray.openhub.ui.activity.DownloadedUpdateActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.file.Files;
import java.io.InputStream;
import java.nio.file.StandardCopyOption;

import io.reactivex.rxjava3.plugins.RxJavaPlugins;
import io.reactivex.rxjava3.schedulers.TestScheduler;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class AppUpdaterUiTest {
    private static final String DOWNLOAD_KEY = "updateVerifiedDownload.OrekiDawson/OpenHub";
    private static final String RELEASE_PATH = "https://github.com/OrekiDawson/OpenHub/releases/download/";

    @Test
    public void 同签名旧包冒用较新发行标签时拒绝安装() throws Exception {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        var preferences = PrefUtils.getDefaultSp();
        String previous = preferences.getString(DOWNLOAD_KEY, null);
        var automation = instrumentation.getUiAutomation();
        var accessibility = automation.getServiceInfo();
        int previousFlags = accessibility.flags;
        File directory = new File(context.getCacheDir(), "app-updates");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        File file = File.createTempFile("update-old-", ".apk", directory);
        Activity page = null;
        Activity notification = null;
        Instrumentation.ActivityMonitor installer = null;
        try {
            assertTrue(preferences.edit().remove(DOWNLOAD_KEY).commit());
            accessibility.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            automation.setServiceInfo(accessibility);
            page = instrumentation.startActivitySync(new Intent(context, AboutActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Files.copy(new File(context.getApplicationInfo().sourceDir).toPath(), file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
            Uri uri = FileProvider.getUriForFile(context, BuildConfig.APPLICATION_ID + ".fileProvider", file);
            String url = RELEASE_PATH + "v999.0.0/app-" + BuildConfig.FLAVOR + "-release.apk";
            try (InputStream input = Files.newInputStream(file.toPath())) {
                String digest = Checksums.sha256(input);
                assertEquals(uri, AppUpdater.recordVerifiedDownload(url, digest, uri));
                installer = monitorInstaller(instrumentation);
                notification = instrumentation.startActivitySync(new Intent(context, DownloadedUpdateActivity.class)
                        .putExtra(AppUpdater.EXTRA_DOWNLOADED_UPDATE_URL, url)
                        .putExtra(AppUpdater.EXTRA_DOWNLOADED_UPDATE_DIGEST, digest)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
            var install = waitForButton(instrumentation, notification.getString(R.string.install));
            assertNotNull(install);
            assertTrue(install.performAction(AccessibilityNodeInfo.ACTION_CLICK));
            waitForReturn(page);
            instrumentation.waitForIdleSync();
            assertEquals(0, installer.getHits());
            assertFalse(preferences.contains(DOWNLOAD_KEY));
        } finally {
            if (installer != null) instrumentation.removeMonitor(installer);
            if (notification != null) instrumentation.runOnMainSync(notification::finish);
            if (page != null) instrumentation.runOnMainSync(page::finish);
            preferences.edit().putString(DOWNLOAD_KEY, previous).commit();
            accessibility.flags = previousFlags;
            automation.setServiceInfo(accessibility);
            Files.deleteIfExists(file.toPath());
        }
    }

    @Test
    public void 已校验更新可从应用内再次打开() throws Exception {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        var automation = instrumentation.getUiAutomation();
        var accessibility = automation.getServiceInfo();
        int previousFlags = accessibility.flags;
        var context = instrumentation.getTargetContext();
        var prefs = PrefUtils.getDefaultSp();
        String key = DOWNLOAD_KEY;
        String previous = prefs.getString(key, null);
        String name = "app-" + BuildConfig.FLAVOR + "-release.apk";
        File directory = new File(context.getCacheDir(), "app-updates");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        File file = File.createTempFile("update-ui-", ".apk", directory);
        AboutActivity activity = null;
        android.app.Activity notification = null;
        try {
            assertTrue(prefs.edit().remove(key).commit());
            accessibility.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            automation.setServiceInfo(accessibility);
            try (InputStream fixture = "true".equals(InstrumentationRegistry.getArguments().getString("verifyNewerApk"))
                    ? Files.newInputStream(new File(context.getCacheDir(), "newer-update.apk").toPath())
                    : instrumentation.getContext().getAssets().open("updater-candidate.apk")) {
                Files.copy(fixture, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            var archive = context.getPackageManager().getPackageArchiveInfo(file.getPath(), 0);
            assertNotNull(archive);
            assertTrue(archive.getLongVersionCode() > BuildConfig.VERSION_CODE);
            assertTrue(AppUpdater.compare(archive.versionName, BuildConfig.VERSION_NAME) > 0);
            String tag = "v" + archive.versionName;
            String url = RELEASE_PATH + tag + "/" + name;
            assertTrue(AppUpdater.passesUpdateIdentityCheck(context.getPackageManager(), file, tag));
            String digest;
            try (InputStream input = Files.newInputStream(file.toPath())) {
                digest = Checksums.sha256(input);
            }
            Uri uri = FileProvider.getUriForFile(context, BuildConfig.APPLICATION_ID + ".fileProvider", file);
            File removed = File.createTempFile("update-ui-removed-", ".apk", directory);
            try {
                Uri missing = FileProvider.getUriForFile(context, BuildConfig.APPLICATION_ID + ".fileProvider", removed);
                AppUpdater.recordVerifiedDownload(RELEASE_PATH + "v999.1.0/" + name, digest, missing);
            } finally {
                Files.deleteIfExists(removed.toPath());
            }
            AppUpdater.recordVerifiedDownload(url, digest, uri);
            activity = (AboutActivity) instrumentation.startActivitySync(
                    new Intent(context, AboutActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            AboutActivity page = activity;
            // 从正常入口打开待安装记录，夹具不会交给 Android 安装器。
            instrumentation.runOnMainSync(() -> AppUpdater.check(page, true));
            assertNotNull(waitForButton(instrumentation, page.getString(R.string.install)));
            var cancel = waitForButton(instrumentation, page.getString(R.string.cancel));
            assertNotNull(cancel);
            assertTrue(cancel.performAction(AccessibilityNodeInfo.ACTION_CLICK));
            notification = instrumentation.startActivitySync(new Intent(context, DownloadedUpdateActivity.class)
                    .putExtra(AppUpdater.EXTRA_DOWNLOADED_UPDATE_URL, url)
                    .putExtra(AppUpdater.EXTRA_DOWNLOADED_UPDATE_DIGEST, digest)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            assertNotNull(waitForButton(instrumentation, page.getString(R.string.install)));
            cancel = waitForButton(instrumentation, page.getString(R.string.cancel));
            assertNotNull(cancel);
            assertTrue(cancel.performAction(AccessibilityNodeInfo.ACTION_CLICK));
            waitForReturn(page);

            notification = instrumentation.startActivitySync(new Intent(context, DownloadedUpdateActivity.class)
                    .putExtra(AppUpdater.EXTRA_DOWNLOADED_UPDATE_URL, url)
                    .putExtra(AppUpdater.EXTRA_DOWNLOADED_UPDATE_DIGEST, digest)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            var install = waitForButton(instrumentation, page.getString(R.string.install));
            assertNotNull(install);
            var scheduler = new TestScheduler();
            var previousIo = RxJavaPlugins.getIoSchedulerHandler();
            var installer = monitorInstaller(instrumentation);
            try {
                // 暂停校验任务，确保点取消时仍处于可见的校验状态。
                RxJavaPlugins.setIoSchedulerHandler(ignored -> scheduler);
                assertTrue(install.performAction(AccessibilityNodeInfo.ACTION_CLICK));
                assertNotNull(waitForText(instrumentation, page.getString(R.string.update_verifying_package), false));
                cancel = waitForButton(instrumentation, page.getString(R.string.cancel));
                assertNotNull(cancel);
                assertTrue(cancel.performAction(AccessibilityNodeInfo.ACTION_CLICK));
                waitForReturn(page);
                scheduler.triggerActions();
                instrumentation.waitForIdleSync();
                assertEquals(0, installer.getHits());

                // 实际版本与标签吻合的同签名夹具应打开安装器。
                notification = instrumentation.startActivitySync(new Intent(context, DownloadedUpdateActivity.class)
                        .putExtra(AppUpdater.EXTRA_DOWNLOADED_UPDATE_URL, url)
                        .putExtra(AppUpdater.EXTRA_DOWNLOADED_UPDATE_DIGEST, digest)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                install = waitForButton(instrumentation, page.getString(R.string.install));
                assertNotNull(install);
                assertTrue(install.performAction(AccessibilityNodeInfo.ACTION_CLICK));
                assertNotNull(waitForText(instrumentation, page.getString(R.string.update_verifying_package), false));
                scheduler.triggerActions();
                waitForReturn(page);
                assertEquals(1, installer.getHits());

                // 验证更高版本的下载记录替换旧记录后，旧校验回调不能继续打开安装器。
                notification = instrumentation.startActivitySync(new Intent(context, DownloadedUpdateActivity.class)
                        .putExtra(AppUpdater.EXTRA_DOWNLOADED_UPDATE_URL, url)
                        .putExtra(AppUpdater.EXTRA_DOWNLOADED_UPDATE_DIGEST, digest)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                install = waitForButton(instrumentation, page.getString(R.string.install));
                assertNotNull(install);
                assertTrue(install.performAction(AccessibilityNodeInfo.ACTION_CLICK));
                assertNotNull(waitForText(instrumentation, page.getString(R.string.update_verifying_package), false));
                String newerUrl = RELEASE_PATH + "v999.1.0/" + name;
                AppUpdater.recordVerifiedDownload(newerUrl, digest, uri);
                scheduler.triggerActions();
                waitForReturn(page);
                assertEquals(1, installer.getHits());
                assertTrue(prefs.getString(key, "").startsWith(newerUrl + "\n"));
                prefs.edit().remove(key).commit();
                AppUpdater.recordVerifiedDownload(url, digest, uri);

                // 此分支的文件身份校验通过，只有 SHA-256 不匹配才能阻止安装。
                File replacement = new File(context.getCacheDir(), "different-checksum.apk");
                String recordedDigest = digest;
                if ("true".equals(InstrumentationRegistry.getArguments().getString("verifyChangedChecksum"))) {
                    Files.copy(replacement.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                } else {
                    recordedDigest = "0".repeat(64);
                    AppUpdater.recordVerifiedDownload(url, recordedDigest, uri);
                }
                assertTrue(AppUpdater.passesUpdateIdentityCheck(context.getPackageManager(), file, tag));
                try (InputStream input = Files.newInputStream(file.toPath())) {
                    assertFalse(recordedDigest.equals(Checksums.sha256(input)));
                }
                notification = instrumentation.startActivitySync(new Intent(context, DownloadedUpdateActivity.class)
                        .putExtra(AppUpdater.EXTRA_DOWNLOADED_UPDATE_URL, url)
                        .putExtra(AppUpdater.EXTRA_DOWNLOADED_UPDATE_DIGEST, recordedDigest)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                install = waitForButton(instrumentation, page.getString(R.string.install));
                assertNotNull(install);
                assertTrue(install.performAction(AccessibilityNodeInfo.ACTION_CLICK));
                assertNotNull(waitForText(instrumentation, page.getString(R.string.update_verifying_package), false));
                scheduler.triggerActions();
                waitForReturn(page);
                assertEquals(1, installer.getHits());
                assertFalse(prefs.contains(key));

                File incompatibleApk;
                if ("true".equals(InstrumentationRegistry.getArguments().getString("verifyUnrelatedSigner"))) {
                    // 可选实测夹具使用同包名的独立 CI 候选签名。
                    incompatibleApk = new File(context.getCacheDir(), "unrelated-signer.apk");
                    var candidate = context.getPackageManager().getPackageArchiveInfo(incompatibleApk.getPath(),
                            PackageManager.GET_SIGNING_CERTIFICATES);
                    assertNotNull(candidate);
                    assertEquals(BuildConfig.APPLICATION_ID, candidate.packageName);
                    assertEquals(AppUpdater.versionOf(tag), candidate.versionName);
                    assertTrue(candidate.getLongVersionCode() >= BuildConfig.VERSION_CODE);
                    assertNotNull(candidate.signingInfo);
                } else {
                    incompatibleApk = new File(instrumentation.getContext().getApplicationInfo().sourceDir);
                }
                Files.copy(incompatibleApk.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                assertFalse(AppUpdater.passesUpdateIdentityCheck(context.getPackageManager(), file, tag));
                String incompatibleDigest;
                try (InputStream input = Files.newInputStream(file.toPath())) {
                    incompatibleDigest = Checksums.sha256(input);
                }
                AppUpdater.recordVerifiedDownload(url, incompatibleDigest, uri);
                notification = instrumentation.startActivitySync(new Intent(context, DownloadedUpdateActivity.class)
                        .putExtra(AppUpdater.EXTRA_DOWNLOADED_UPDATE_URL, url)
                        .putExtra(AppUpdater.EXTRA_DOWNLOADED_UPDATE_DIGEST, incompatibleDigest)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                install = waitForButton(instrumentation, page.getString(R.string.install));
                assertNotNull(install);
                assertTrue(install.performAction(AccessibilityNodeInfo.ACTION_CLICK));
                assertNotNull(waitForText(instrumentation, page.getString(R.string.update_verifying_package), false));
                scheduler.triggerActions();
                waitForReturn(page);
                assertEquals(1, installer.getHits());
                assertFalse(prefs.contains(key));
            } finally {
                RxJavaPlugins.setIoSchedulerHandler(previousIo);
                instrumentation.removeMonitor(installer);
            }
        } finally {
            if (notification != null) instrumentation.runOnMainSync(notification::finish);
            if (activity != null) instrumentation.runOnMainSync(activity::finish);
            prefs.edit().putString(key, previous).commit();
            accessibility.flags = previousFlags;
            automation.setServiceInfo(accessibility);
            Files.deleteIfExists(file.toPath());
        }
    }

    private Instrumentation.ActivityMonitor monitorInstaller(Instrumentation instrumentation)
            throws IntentFilter.MalformedMimeTypeException {
        var filter = new IntentFilter(Intent.ACTION_VIEW);
        filter.addDataScheme("content");
        filter.addDataType("application/vnd.android.package-archive");
        return instrumentation.addMonitor(filter, new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null), true);
    }

    private void waitForReturn(Activity activity) {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SignInWatch.resumedActivity() != activity && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(100);
        }
        assertTrue(SignInWatch.resumedActivity() == activity);
    }

    private AccessibilityNodeInfo waitForButton(Instrumentation instrumentation, String label) {
        return waitForText(instrumentation, label, true);
    }

    private AccessibilityNodeInfo waitForText(Instrumentation instrumentation, String label, boolean clickable) {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            for (var window : instrumentation.getUiAutomation().getWindows()) {
                AccessibilityNodeInfo root = window.getRoot();
                if (root == null || !BuildConfig.APPLICATION_ID.equals(String.valueOf(root.getPackageName()))) continue;
                for (var node : root.findAccessibilityNodeInfosByText(label)) {
                    if (node.isVisibleToUser() && (!clickable || node.isClickable())
                            && label.equalsIgnoreCase(String.valueOf(node.getText()))) {
                        return node;
                    }
                }
            }
            SystemClock.sleep(100);
        }
        return null;
    }
}
