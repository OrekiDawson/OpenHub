package com.thirtydegreesray.openhub.service

import android.app.NotificationManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thirtydegreesray.openhub.BuildConfig
import com.thirtydegreesray.openhub.util.Checksums
import com.thirtydegreesray.openhub.util.PrefUtils
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class UpdateDownloadTest {
    @Test
    fun 版本不符的下载不会替换已验证的待安装包() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val preferences = PrefUtils.getDefaultSp()
        val key = "updateVerifiedDownload.OrekiDawson/OpenHub"
        val previous = preferences.getString(key, null)
        val fixture = instrumentation.context.assets.open("updater-candidate.apk").use { it.readBytes() }
        val digest = Checksums.sha256(fixture.inputStream())
        val directory = File(context.cacheDir, "app-updates")
        val packageFile = File(directory, "$digest.apk")
        val existingPackage = packageFile.exists()
        val service = object : DownloadService() {
            init { attachBaseContext(context) }
        }
        val requests = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request.url.toString()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("fixture").body(fixture.toResponseBody()).build()
        }.build()
        val name = "app-${BuildConfig.FLAVOR}-release.apk"
        val acceptedUrl = "https://github.com/OrekiDawson/OpenHub/releases/download/v999.0.0/$name"
        val mismatchedUrl = acceptedUrl.replace("v999.0.0", "v999.0.1")
        val taskConstructor = DownloadService::class.java.declaredClasses.single { it.simpleName == "Task" }
            .getDeclaredConstructor(DownloadService::class.java, Integer.TYPE, String::class.java,
                String::class.java, String::class.java, java.lang.Boolean.TYPE)
            .apply { isAccessible = true }
        val acceptedId = Int.MAX_VALUE - 512
        val rejectedId = acceptedId + 1
        var retainedRecord: String? = null
        try {
            assertTrue(preferences.edit().remove(key).commit())
            instrumentation.runOnMainSync {
                service.onCreate()
                try {
                    DownloadService::class.java.getDeclaredField("client").apply { isAccessible = true }
                        .set(service, client)
                    (taskConstructor.newInstance(service, acceptedId, acceptedUrl, name, digest, true) as Runnable).run()
                    retainedRecord = preferences.getString(key, null)
                    (taskConstructor.newInstance(service, rejectedId, mismatchedUrl, name, digest, true) as Runnable).run()
                } finally {
                    service.onDestroy()
                }
            }
            assertEquals(listOf(acceptedUrl, mismatchedUrl), requests)
            assertTrue(retainedRecord?.startsWith("$acceptedUrl\n$digest\n") == true)
            assertEquals(retainedRecord, preferences.getString(key, null))
            assertEquals(digest, packageFile.inputStream().use { Checksums.sha256(it) })
        } finally {
            preferences.edit().putString(key, previous).commit()
            if (!existingPackage) packageFile.delete()
            context.getSystemService(NotificationManager::class.java)?.run {
                cancel(acceptedId)
                cancel(rejectedId)
            }
        }
    }
}
