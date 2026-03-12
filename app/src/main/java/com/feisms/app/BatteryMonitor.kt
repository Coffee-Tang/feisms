package com.feisms.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.feisms.app.data.ConfigStore
import com.feisms.app.data.LogStore
import com.feisms.app.network.FeishuClient
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class BatteryMonitor(private val context: Context) {

    private val executor = Executors.newSingleThreadExecutor()
    private val alertSent = AtomicBoolean(false)
    private val logStore = LogStore.getInstance(context)

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
            val percentage = (level * 100) / scale
            val isCharging = plugged != 0

            if (isCharging) {
                alertSent.set(false)
                return
            }

            if (percentage <= 20 && !alertSent.getAndSet(true)) {
                sendBatteryAlert(percentage)
            }
        }
    }

    fun start() {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        context.registerReceiver(batteryReceiver, filter)
    }

    fun stop() {
        try { context.unregisterReceiver(batteryReceiver) } catch (_: Exception) {}
    }

    private fun sendBatteryAlert(level: Int) {
        val configStore = ConfigStore(context)
        if (!configStore.batteryAlertEnabled) return
        val webhookUrl = configStore.batteryWebhookUrl
        if (webhookUrl.isBlank()) return

        val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val json = FeishuClient.buildBatteryAlertJson(level, timeStr)

        executor.execute {
            val result = FeishuClient.sendWithRetry(webhookUrl, json)
            if (!result.success) {
                logStore.addError("低电量告警发送失败: ${result.error}")
            }
        }
    }
}
