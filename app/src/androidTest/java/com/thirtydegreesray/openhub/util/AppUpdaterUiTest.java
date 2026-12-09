package com.thirtydegreesray.openhub.util;

import android.app.Instrumentation;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.core.content.FileProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.thirtydegreesray.openhub.BuildConfig;
import com.thirtydegreesray.openhub.R;
import com.thirtydegreesray.openhub.ui.activity.AboutActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.file.Files;
import java.io.ByteArrayInputStream;


import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class AppUpdaterUiTest {
    @Test
    public void 已校验更新可从应用内再次打开() throws Exception {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        var prefs = PrefUtils.getDefaultSp();
        String key = "updateVerifiedDownload.OrekiDawson/OpenHub";
        String previous = prefs.getString(key, null);
        String name = "app-" + BuildConfig.FLAVOR + "-release.apk";
        String url = "https://github.com/OrekiDawson/OpenHub/releases/download/v999.0.0/" + name;
        byte[] bytes = {1};
        String digest = Checksums.sha256(new ByteArrayInputStream(bytes));
        File directory = new File(context.getCacheDir(), "app-updates");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        File file = File.createTempFile("update-ui-", ".apk", directory);
        AboutActivity activity = null;
        try {
            Files.write(file.toPath(), bytes);
            Uri uri = FileProvider.getUriForFile(context, BuildConfig.APPLICATION_ID + ".fileProvider", file);
            File removed = File.createTempFile("update-ui-removed-", ".apk", directory);
            try {
                Uri missing = FileProvider.getUriForFile(context, BuildConfig.APPLICATION_ID + ".fileProvider", removed);
                AppUpdater.recordVerifiedDownload(url.replace("v999.0.0", "v999.1.0"), digest, missing);
            } finally {
                Files.deleteIfExists(removed.toPath());
            }
            AppUpdater.recordVerifiedDownload(url, digest, uri);
            activity = (AboutActivity) instrumentation.startActivitySync(
                    new Intent(context, AboutActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            AboutActivity page = activity;
            // 从正常入口打开待安装记录，夹具不会交给 Android 安装器。
            instrumentation.runOnMainSync(() -> AppUpdater.check(page, true));
            long deadline = SystemClock.uptimeMillis() + 10_000;
            boolean found = false;
            while (!found && SystemClock.uptimeMillis() < deadline) {
                AccessibilityNodeInfo root = instrumentation.getUiAutomation().getRootInActiveWindow();
                found = root != null && root.findAccessibilityNodeInfosByText(page.getString(R.string.install))
                        .stream().anyMatch(node -> node.isVisibleToUser()
                                && page.getString(R.string.install).contentEquals(node.getText()));
                if (!found) SystemClock.sleep(100);
            }
            assertTrue(found);
        } finally {
            if (activity != null) instrumentation.runOnMainSync(activity::finish);
            prefs.edit().putString(key, previous).commit();
            Files.deleteIfExists(file.toPath());
        }
    }
}
