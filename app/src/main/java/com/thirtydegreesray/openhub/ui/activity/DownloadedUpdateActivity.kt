package com.thirtydegreesray.openhub.ui.activity

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.thirtydegreesray.openhub.util.AppUpdater

/** 从下载通知打开独立的安装确认页，关闭后返回原页面。 */
class DownloadedUpdateActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppUpdater.openDownloadedUpdate(this, intent)
    }
}
