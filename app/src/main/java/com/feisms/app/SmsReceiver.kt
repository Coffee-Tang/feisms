package com.feisms.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Telephony
import android.util.Log
import com.feisms.app.data.LogStore

class SmsReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "SmsReceiver"
        private const val WAKE_LOCK_TAG = "FeiSMS:SmsReceiver"
        private const val WAKE_LOCK_TIMEOUT = 60000L // 60秒
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            WAKE_LOCK_TAG
        )
        wakeLock.acquire(WAKE_LOCK_TIMEOUT)

        try {
            val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            if (messages.isNullOrEmpty()) return

            val simSlot = intent.getIntExtra("android.telephony.extra.SLOT_INDEX",
                intent.getIntExtra("slot", 0))

            val sender = messages[0].originatingAddress ?: "unknown"
            val body = messages.joinToString("") { it.messageBody ?: "" }
            val timestamp = messages[0].timestampMillis

            Log.d(TAG, "SMS received from $sender, starting ForwardService")

            val serviceIntent = Intent(context, ForwardService::class.java).apply {
                putExtra(ForwardService.EXTRA_SENDER, sender)
                putExtra(ForwardService.EXTRA_BODY, body)
                putExtra(ForwardService.EXTRA_TIMESTAMP, timestamp)
                putExtra(ForwardService.EXTRA_SIM_SLOT, simSlot)
            }

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            } catch (e: Exception) {
                // 某些厂商 ROM 在后台启动前台服务会抛异常
                Log.e(TAG, "Failed to start ForwardService", e)
                LogStore.getInstance(context).addError("启动转发服务失败: ${e.message}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error processing received SMS", e)
            try {
                LogStore.getInstance(context).addError("短信接收处理异常: ${e.message}")
            } catch (_: Exception) {}
        } finally {
            if (wakeLock.isHeld) {
                wakeLock.release()
            }
        }
    }
}
