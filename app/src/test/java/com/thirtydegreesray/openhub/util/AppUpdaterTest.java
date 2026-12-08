package com.thirtydegreesray.openhub.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AppUpdaterTest {

    @Test
    public void 更新源与偏好记录绑定独立仓库() throws Exception {
        assertEquals("OrekiDawson", AppUpdater.OWNER);
        assertEquals("OpenHub", AppUpdater.REPO);
        for (String fieldName : new String[]{"PREF_SKIPPED", "PREF_LAST_CHECK"}) {
            java.lang.reflect.Field field = AppUpdater.class.getDeclaredField(fieldName);
            field.setAccessible(true);
            assertTrue(((String) field.get(null)).endsWith(".OrekiDawson/OpenHub"));
        }
    }

    @Test
    public void 缺少发行链接时回退到本项目() throws Exception {
        java.lang.reflect.Method method = AppUpdater.class.getDeclaredMethod(
                "releaseUrl", com.thirtydegreesray.openhub.mvp.model.Release.class);
        method.setAccessible(true);
        com.thirtydegreesray.openhub.mvp.model.Release release =
                new com.thirtydegreesray.openhub.mvp.model.Release();
        assertEquals("https://github.com/OrekiDawson/OpenHub/releases/latest", method.invoke(null, release));
    }

    @Test
    public void releasesAreNewerThanTheirTestBuilds() {
        assertTrue(AppUpdater.compare("3.5.0", "3.4.1") > 0);
        assertTrue(AppUpdater.compare("3.4.1", "3.4.1-tears.9") > 0);
        assertTrue(AppUpdater.compare("3.5.0-tears.10", "3.5.0-tears.9") > 0);
        assertTrue(AppUpdater.compare("3.10.0", "3.9.9") > 0);
        assertEquals(0, AppUpdater.compare("3.5", "3.5.0"));
        assertTrue(AppUpdater.compare("3.4.2-tears.1", "3.5.0") < 0);
    }
}
