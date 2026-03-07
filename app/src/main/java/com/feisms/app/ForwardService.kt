package com.feisms.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.provider.Telephony
import android.util.Log
import com.feisms.app.data.ConfigStore
import com.feisms.app.network.FeishuClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class ForwardService : Service() {

    companion object {
        const val EXTRA_SENDER = "extra_sender"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_TIMESTAMP = "extra_timestamp"
        const val EXTRA_SIM_SLOT = "extra_sim_slot"

        private const val CHANNEL_ID = "feisms_forward_channel"
        private const val NOTIFICATION_ID = 1
        private const val TAG = "ForwardService"
    }

    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var configStore: ConfigStore
    private lateinit var batteryMonitor: BatteryMonitor

    override fun onCreate() {
        super.onCreate()
        configStore = ConfigStore(this)
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        batteryMonitor = BatteryMonitor(this)
        batteryMonitor.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.let { handleSmsForward(it) }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        batteryMonitor.stop()
    }

    private fun handleSmsForward(intent: Intent) {
        val sender = intent.getStringExtra(EXTRA_SENDER) ?: return
        val body = intent.getStringExtra(EXTRA_BODY) ?: return
        val timestamp = intent.getLongExtra(EXTRA_TIMESTAMP, System.currentTimeMillis())
        val simSlot = intent.getIntExtra(EXTRA_SIM_SLOT, 0)

        if (!configStore.globalEnabled) return

        val rule = configStore.findRuleForSim(simSlot) ?: return

        val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            .format(Date(timestamp))

        val cardJson = FeishuClient.buildCardJson(
            simName = rule.simDisplayName,
            simSlot = rule.simSlotIndex,
            phoneNumber = rule.simPhoneNumber,
            sender = sender,
            time = timeStr,
            body = body
        )

        executor.execute {
            val success = FeishuClient.sendWithRetry(rule.webhookUrl, cardJson)
            if (success) {
                // 转发成功，标记短信为已读
                markSmsAsRead(sender, timestamp, body)
            } else {
                Log.e(TAG, "Failed to forward SMS from $sender via SIM slot $simSlot")
            }
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "短信转发服务",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "FeiSMS 短信转发后台服务"
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("FeiSMS")
            .setContentText("短信转发服务运行中")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    /**
     * 标记短信为已读
     * @param sender 发送者号码
     * @param timestamp 短信时间戳
     * @param body 短信内容
     */
    private fun markSmsAsRead(sender: String, timestamp: Long, body: String) {
        try {
            // 查询短信，匹配发送者和时间戳
            val uri = Telephony.Sms.Inbox.CONTENT_URI
            val projection = arrayOf(Telephony.Sms._ID)

            // 时间戳允许 5 秒误差
            val timeDiff = 5000L
            val selection = "${Telephony.Sms.ADDRESS} = ? AND ${Telephony.Sms.DATE} BETWEEN ? AND ? AND ${Telephony.Sms.READ} = 0"
            val selectionArgs = arrayOf(
                sender,
                (timestamp - timeDiff).toString(),
                (timestamp + timeDiff).toString()
            )

            contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idIndex = cursor.getColumnIndex(Telephony.Sms._ID)
                    val smsId = cursor.getLong(idIndex)

                    // 更新为已读
                    val values = ContentValues().apply {
                        put(Telephony.Sms.READ, 1)
                    }
                    val updated = contentResolver.update(
                        Uri.withAppendedPath(uri, smsId.toString()),
                        values,
                        null,
                        null
                    )

                    if (updated > 0) {
                        Log.d(TAG, "Marked SMS as read: ID=$smsId, sender=$sender")
                    } else {
                        Log.w(TAG, "Failed to mark SMS as read: ID=$smsId")
                    }
                } else {
                    Log.w(TAG, "SMS not found in database: sender=$sender, timestamp=$timestamp")
                }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "No permission to mark SMS as read", e)
        } catch (e: Exception) {
            Log.e(TAG, "Error marking SMS as read", e)
        }
    }
}
