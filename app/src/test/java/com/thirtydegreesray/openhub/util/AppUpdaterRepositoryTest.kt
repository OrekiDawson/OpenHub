package com.thirtydegreesray.openhub.util

import org.junit.Assert.assertEquals
import org.junit.Test

class AppUpdaterRepositoryTest {
    @Test
    fun updaterTargetsThisFork() {
        assertEquals("OrekiDawson", AppUpdater.OWNER)
        assertEquals("OpenHub", AppUpdater.REPO)
    }
}
