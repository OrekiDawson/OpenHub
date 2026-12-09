package com.thirtydegreesray.openhub.ui.widget;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.util.TypedValue;
import android.app.Instrumentation;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.preference.PreferenceManager;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.thirtydegreesray.openhub.R;
import com.thirtydegreesray.openhub.ui.activity.AboutActivity;
import com.google.android.material.button.MaterialButton;
import com.thirtydegreesray.openhub.ui.activity.LoginActivity;
import com.thirtydegreesray.openhub.util.AppUtils;
import com.thirtydegreesray.openhub.util.PrefUtils;
import com.thirtydegreesray.openhub.util.ViewUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class DefaultAccentTest {
    @Test
    public void 新安装跟随系统明暗并保留手动主题选择() {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        var preferences = PrefUtils.getDefaultSp();
        String previous = preferences.getString(PrefUtils.THEME, null);
        Configuration lightConfig = new Configuration();
        lightConfig.uiMode = Configuration.UI_MODE_NIGHT_NO;
        Configuration darkConfig = new Configuration();
        darkConfig.uiMode = Configuration.UI_MODE_NIGHT_YES;
        Context light = context.createConfigurationContext(lightConfig);
        Context dark = context.createConfigurationContext(darkConfig);
        try {
            preferences.edit().remove(PrefUtils.THEME).commit();
            assertEquals(PrefUtils.FOLLOW_SYSTEM, PrefUtils.getThemeMode());
            assertEquals(PrefUtils.LIGHT_INDIGO, PrefUtils.getTheme(light));
            assertEquals(PrefUtils.DARK, PrefUtils.getTheme(dark));
            org.junit.Assert.assertFalse(AppUtils.isNightMode(light));
            assertTrue(AppUtils.isNightMode(dark));
            preferences.edit().putString(PrefUtils.THEME, PrefUtils.AMOLED_DARK).commit();
            assertEquals(PrefUtils.AMOLED_DARK, PrefUtils.getTheme(light));
            assertEquals(PrefUtils.AMOLED_DARK, PrefUtils.getTheme(dark));
        } finally {
            preferences.edit().putString(PrefUtils.THEME, previous).commit();
        }
    }

    @Test
    public void 默认主题与色板使用相同的Fluent蓝() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        int expected = 0xff0078d4;
        assertEquals(expected, context.getResources().getIntArray(R.array.accent_color_array)[0]);
        for (int theme : new int[]{R.style.ThemeLight_LightBlue, R.style.ThemeDark_LightBlue,
                R.style.ThemeAmoledDark_LightBlue, R.style.ThemeLightTeal_LightBlue}) {
            Context themed = new android.view.ContextThemeWrapper(context, theme);
            TypedValue value = new TypedValue();
            assertTrue(themed.getTheme().resolveAttribute(androidx.appcompat.R.attr.colorAccent, value, true));
            int actual = value.resourceId != 0 ? themed.getColor(value.resourceId) : value.data;
            assertEquals(expected, actual);
        }
    }

    @Test
    public void 已保存的颜色在明暗主题中生效() {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        SharedPreferences preferences = PrefUtils.getDefaultSp();
        String previousTheme = preferences.getString(PrefUtils.THEME, null);
        int previousSeed = preferences.getInt(PrefUtils.ACCENT_SEED, 0);
        int previousIndex = preferences.getInt(PrefUtils.ACCENT_COLOR, -1);
        try {
            preferences.edit().putInt(PrefUtils.ACCENT_SEED, 0xffaf3e54)
                    .putInt(PrefUtils.ACCENT_COLOR, PrefUtils.LIGHT_BLUE).commit();
            int light = readAccent(instrumentation, PrefUtils.LIGHT_INDIGO);
            int dark = readAccent(instrumentation, PrefUtils.DARK);
            assertNotEquals(0xff0078d4, light);
            assertNotEquals(0xff0078d4, dark);
            assertNotEquals(light, dark);
        } finally {
            SharedPreferences.Editor editor = preferences.edit().putString(PrefUtils.THEME, previousTheme);
            if (previousSeed == 0) editor.remove(PrefUtils.ACCENT_SEED);
            else editor.putInt(PrefUtils.ACCENT_SEED, previousSeed);
            if (previousIndex == -1) editor.remove(PrefUtils.ACCENT_COLOR);
            else editor.putInt(PrefUtils.ACCENT_COLOR, previousIndex);
            editor.commit();
        }
    }

    private int readAccent(Instrumentation instrumentation, String theme) {
        PrefUtils.getDefaultSp().edit().putString(PrefUtils.THEME, theme).commit();
        Context context = instrumentation.getTargetContext();
        AboutActivity activity = (AboutActivity) instrumentation.startActivitySync(
                new Intent(context, AboutActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        int[] accent = new int[1];
        instrumentation.runOnMainSync(() -> {
            accent[0] = ViewUtils.getAccentColor(activity);
            activity.finish();
        });
        return accent[0];
    }

    @Test
    public void 取色器确认后保存且可恢复默认() {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        SharedPreferences preferences = PrefUtils.getDefaultSp();
        int previousSeed = preferences.getInt(PrefUtils.ACCENT_SEED, 0);
        int previousIndex = preferences.getInt(PrefUtils.ACCENT_COLOR, -1);
        String previousRecent = preferences.getString(PrefUtils.RECENT_ACCENTS, null);
        preferences.edit().remove(PrefUtils.ACCENT_SEED)
                .putInt(PrefUtils.ACCENT_COLOR, PrefUtils.LIGHT_BLUE).commit();
        AboutActivity activity = (AboutActivity) instrumentation.startActivitySync(
                new Intent(instrumentation.getTargetContext(), AboutActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Runnable openPicker = () -> instrumentation.runOnMainSync(() -> {
            var screen = new PreferenceManager(activity).inflateFromResource(activity, R.xml.settings, null);
            var preference = screen.findPreference(PrefUtils.ACCENT_COLOR);
            assertNotNull(preference);
            preference.performClick();
        });
        try {
            openPicker.run();
            setHex(instrumentation, "#123456");
            click(instrumentation, activity.getString(R.string.cancel));
            assertEquals(0, preferences.getInt(PrefUtils.ACCENT_SEED, 0));

            openPicker.run();
            setHex(instrumentation, "#123456");
            click(instrumentation, activity.getString(R.string.save));
            assertEquals(0xff123456, preferences.getInt(PrefUtils.ACCENT_SEED, 0));
            assertTrue(preferences.getString(PrefUtils.RECENT_ACCENTS, "").startsWith("123456"));

            openPicker.run();
            click(instrumentation, activity.getString(R.string.accent_reset));
            click(instrumentation, activity.getString(R.string.save));
            assertEquals(0, preferences.getInt(PrefUtils.ACCENT_SEED, 0));
            assertEquals(PrefUtils.LIGHT_BLUE, preferences.getInt(PrefUtils.ACCENT_COLOR, -1));
        } finally {
            instrumentation.runOnMainSync(activity::finish);
            SharedPreferences.Editor editor = preferences.edit().putString(PrefUtils.RECENT_ACCENTS, previousRecent);
            if (previousSeed == 0) editor.remove(PrefUtils.ACCENT_SEED);
            else editor.putInt(PrefUtils.ACCENT_SEED, previousSeed);
            if (previousIndex == -1) editor.remove(PrefUtils.ACCENT_COLOR);
            else editor.putInt(PrefUtils.ACCENT_COLOR, previousIndex);
            editor.commit();
        }
    }

    private void setHex(Instrumentation instrumentation, String value) {
        Bundle arguments = new Bundle();
        arguments.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value);
        actOn(instrumentation, "HEX", AccessibilityNodeInfo.ACTION_SET_TEXT, arguments);
    }

    @Test
    public void 登录页使用Material按钮并保留令牌入口() {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context context = instrumentation.getTargetContext();
        LoginActivity activity = (LoginActivity) instrumentation.startActivitySync(
                new Intent(context, LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            boolean[] expectedButtons = new boolean[2];
            instrumentation.runOnMainSync(() -> {
                expectedButtons[0] = activity.findViewById(R.id.login_bn) instanceof MaterialButton;
                View card = activity.findViewById(R.id.login_card);
                assertTrue(card.getWidth() > 0);
                assertTrue(card.getWidth() <= activity.getResources().getDimensionPixelSize(R.dimen.login_card_max_width));
                if (activity.findViewById(R.id.token_login_bn) instanceof MaterialButton tokenButton
                        && tokenButton.isShown()) {
                    expectedButtons[1] = true;
                    Rect bounds = new Rect();
                    tokenButton.getDrawingRect(bounds);
                    tokenButton.requestRectangleOnScreen(bounds, true);
                }
            });
            assertTrue("浏览器登录使用 Material 按钮", expectedButtons[0]);
            assertTrue("令牌登录入口可见且使用 Material 按钮", expectedButtons[1]);
            click(instrumentation, activity.getString(R.string.login_with_token));
            var automation = instrumentation.getUiAutomation();
            var info = automation.getServiceInfo();
            info.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            automation.setServiceInfo(info);
            long inputDeadline = SystemClock.uptimeMillis() + 10_000;
            AccessibilityNodeInfo input = null;
            while (input == null && SystemClock.uptimeMillis() < inputDeadline) {
                input = findTokenField(instrumentation, activity);
                if (input == null) SystemClock.sleep(100);
            }
            assertNotNull("令牌对话框的输入控件", input);
            assertTrue(input.isFocused() || input.performAction(AccessibilityNodeInfo.ACTION_FOCUS));
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER);
            String required = activity.getString(R.string.token_empty);
            long deadline = SystemClock.uptimeMillis() + 5_000;
            boolean errorVisible = false;
            while (!errorVisible && SystemClock.uptimeMillis() < deadline) {
                var field = findTokenField(instrumentation, activity);
                errorVisible = field != null && required.equals(String.valueOf(field.getError()));
                if (!errorVisible) SystemClock.sleep(100);
            }
            assertTrue("实体回车应走令牌校验", errorVisible);
            click(instrumentation, activity.getString(R.string.cancel));
        } finally {
            instrumentation.runOnMainSync(activity::finish);
        }
    }

    private AccessibilityNodeInfo findTokenField(Instrumentation instrumentation, LoginActivity activity) {
        String title = activity.getString(R.string.token_login_title);
        String packageName = activity.getPackageName();
        for (var window : instrumentation.getUiAutomation().getWindows()) {
            var root = window.getRoot();
            if (root == null || !packageName.equals(String.valueOf(root.getPackageName()))) continue;
            boolean dialog = root.findAccessibilityNodeInfosByText(title).stream()
                    .anyMatch(node -> title.contentEquals(String.valueOf(node.getText())));
            if (dialog) return findEditable(root);
        }
        return null;
    }

    private AccessibilityNodeInfo findEditable(AccessibilityNodeInfo node) {
        if (node == null || node.isEditable() || "android.widget.EditText".contentEquals(node.getClassName())) return node;
        for (int index = 0; index < node.getChildCount(); index++) {
            var result = findEditable(node.getChild(index));
            if (result != null) return result;
        }
        return null;
    }

    private void click(Instrumentation instrumentation, String label) {
        actOn(instrumentation, label, AccessibilityNodeInfo.ACTION_CLICK, null);
    }

    private void actOn(Instrumentation instrumentation, String label, int action, Bundle arguments) {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            var root = instrumentation.getUiAutomation().getRootInActiveWindow();
            if (root != null) {
                for (var node : root.findAccessibilityNodeInfosByText(label)) {
                    boolean matches = label.contentEquals(node.getText() == null ? "" : node.getText())
                            || label.contentEquals(node.getContentDescription() == null ? "" : node.getContentDescription());
                    if (matches && node.isVisibleToUser() && node.performAction(action, arguments)) {
                        instrumentation.waitForIdleSync();
                        return;
                    }
                }
            }
            SystemClock.sleep(100);
        }
        throw new AssertionError("控件不可操作：" + label);
    }
}
