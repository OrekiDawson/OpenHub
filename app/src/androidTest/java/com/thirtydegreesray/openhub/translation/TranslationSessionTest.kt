package com.thirtydegreesray.openhub.translation

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thirtydegreesray.openhub.AppData
import com.thirtydegreesray.openhub.dao.AuthUser
import com.thirtydegreesray.openhub.mvp.model.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TranslationSessionTest {
    @Test
    fun 账号切换时不使用旧个人资料() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val originalUser = AppData.INSTANCE.loggedUser
            val originalAuth = AppData.INSTANCE.authUser
            try {
                AppData.INSTANCE.loggedUser = User().apply { id = "123"; login = "old-user" }
                AppData.INSTANCE.authUser = null
                assertNull(TranslationSession.currentOwner())
                AppData.INSTANCE.authUser = AuthUser().apply { loginId = "new-user" }
                assertNull(TranslationSession.currentOwner())
                AppData.INSTANCE.authUser = AuthUser().apply { loginId = "OLD-USER" }
                assertEquals("123", TranslationSession.currentOwner())
            } finally {
                AppData.INSTANCE.loggedUser = originalUser
                AppData.INSTANCE.authUser = originalAuth
            }
        }
    }
}
