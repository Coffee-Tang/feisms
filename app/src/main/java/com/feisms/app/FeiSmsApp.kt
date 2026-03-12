package com.feisms.app

import android.app.Application
import android.content.Intent
import com.feisms.app.data.ConfigStore

class FeiSmsApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // 进程启动时，如果转发开关是开的，自动恢复服务
        val configStore = ConfigStore(this)
        if (configStore.globalEnabled) {
            startForegroundService(Intent(this, ForwardService::class.java))
        }
    }
}
