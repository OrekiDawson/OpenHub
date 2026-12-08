package com.thirtydegreesray.openhub.ui.widget;

import android.content.Context;
import android.util.TypedValue;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.thirtydegreesray.openhub.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class DefaultAccentTest {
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
}
