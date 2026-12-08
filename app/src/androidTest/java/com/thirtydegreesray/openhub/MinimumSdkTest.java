package com.thirtydegreesray.openhub;

import android.os.Build;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.assertEquals;

@RunWith(AndroidJUnit4.class)
public class MinimumSdkTest {
    @Test
    public void 安装包声明最低安卓十二L() {
        assertEquals(32, InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getApplicationInfo().minSdkVersion);
    }
}
