package com.feisms.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.feisms.app.data.ConfigStore

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val configStore = ConfigStore(context)
        if (configStore.globalEnabled) {
            val serviceIntent = Intent(context, ForwardService::class.java)
            context.startForegroundService(serviceIntent)
        }
    }
}
