package com.thirtydegreesray.openhub.translation

import com.thirtydegreesray.openhub.AppData

/** 切换账号期间暂不使用旧个人资料对应的翻译配置。 */
internal object TranslationSession {
    fun currentOwner(): String? {
        val account = AppData.INSTANCE.authUser ?: return null
        val profile = AppData.INSTANCE.loggedUser ?: return null
        val login = profile.login?.takeIf { it.isNotBlank() } ?: return null
        if (!login.equals(account.loginId, ignoreCase = true)) return null
        return profile.id?.takeIf { it.isNotBlank() }
    }
}
