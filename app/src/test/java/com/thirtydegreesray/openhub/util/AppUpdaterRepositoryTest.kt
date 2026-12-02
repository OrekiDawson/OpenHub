package com.thirtydegreesray.openhub.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterRepositoryTest {
    @Test
    fun updaterTargetsThisFork() {
        assertEquals("OrekiDawson", AppUpdater.OWNER)
        assertEquals("OpenHub", AppUpdater.REPO)
    }

    @Test
    fun comparesStableReleaseAbovePrereleaseAndIgnoresBuildMetadata() {
        assertEquals(1, AppUpdater.compare("1.2.3", "1.2.3-rc.1"))
        assertEquals(0, AppUpdater.compare("1.2.3+build.5", "1.2.3+build.8"))
    }

    @Test
    fun comparesPrereleaseIdentifiersBySemVerRules() {
        assertTrue(AppUpdater.compare("1.2.3-alpha.2", "1.2.3-alpha.10") < 0)
        assertTrue(AppUpdater.compare("1.2.3-alpha", "1.2.3-alpha-beta") < 0)
        assertTrue(AppUpdater.compare("1.2.3-2", "1.2.3-alpha") < 0)
    }

    @Test
    fun comparesLargeNumericIdentifiersWithoutOverflow() {
        assertTrue(AppUpdater.compare("1.2.3-99999999999999999999", "1.2.3-100000000000000000000") < 0)
    }

    @Test
    fun ignoresInvalidSemanticVersionInsteadOfOfferingUpdate() {
        assertEquals(0, AppUpdater.compare("1.02.3", "1.2.3"))
        assertEquals(0, AppUpdater.compare("1.2", "1.2.0"))
    }
}
