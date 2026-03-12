package com.feisms.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Telephony
import android.util.Log
import com.feisms.app.data.ConfigStore
import com.feisms.app.data.LogStore
import com.feisms.app.model.SmsLog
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
        const val ACTION_WATCHDOG = "com.feisms.app.ACTION_WATCHDOG"

        private const val CHANNEL_ID = "feisms_forward_channel"
        private const val NOTIFICATION_ID = 1
        private const val TAG = "ForwardService"
        private const val WATCHDOG_INTERVAL_MS = 15 * 60 * 1000L // 15分钟
        private const val WATCHDOG_REQUEST_CODE = 1001
    }

    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var configStore: ConfigStore
    private lateinit var logStore: LogStore
    private lateinit var batteryMonitor: BatteryMonitor
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        configStore = ConfigStore(this)
        logStore = LogStore.getInstance(this)
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())

        // 持有 partial wake lock，防止 CPU 休眠后无法处理短信
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FeiSMS:ForwardService").apply {
            acquire()
        }

        batteryMonitor = BatteryMonitor(this)
        batteryMonitor.start()
        scheduleWatchdog()
        logStore.addSystemEvent("服务已启动")
        Log.i(TAG, "ForwardService created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_WATCHDOG -> {
                // 定时自检：服务还活着，重新调度下一次
                Log.d(TAG, "Watchdog check - service alive")
                scheduleWatchdog()
            }
            else -> intent?.let { handleSmsForward(it) }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        batteryMonitor.stop()
        wakeLock?.let { if (it.isHeld) it.release() }
        cancelWatchdog()
        logStore.addSystemEvent("服务已停止")
        Log.w(TAG, "ForwardService destroyed")
    }

    /**
     * 用户从最近任务划掉 App 时触发，尝试自动重启服务
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        Log.w(TAG, "Task removed, scheduling restart")
        logStore.addSystemEvent("App 被划掉，正在自动重启服务")
        scheduleRestart()
    }

    private fun handleSmsForward(intent: Intent) {
        val sender = intent.getStringExtra(EXTRA_SENDER) ?: return
        val body = intent.getStringExtra(EXTRA_BODY) ?: return
        val timestamp = intent.getLongExtra(EXTRA_TIMESTAMP, System.currentTimeMillis())
        val simSlot = intent.getIntExtra(EXTRA_SIM_SLOT, 0)

        val rule = configStore.findRuleForSim(simSlot)
        val simName = rule?.simDisplayName ?: "SIM ${simSlot + 1}"

        val logId = logStore.nextId()
        val log = SmsLog(
            id = logId,
            timestamp = timestamp,
            sender = sender,
            body = body,
            simSlot = simSlot,
            simName = simName,
            status = SmsLog.Status.RECEIVED
        )
        logStore.addLog(log)

        if (!configStore.globalEnabled || rule == null) return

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
            try {
                val result = FeishuClient.sendWithRetry(rule.webhookUrl, cardJson)
                if (result.success) {
                    logStore.updateStatus(logId, SmsLog.Status.FORWARDED)
                    markSmsAsRead(sender, timestamp, body)
                } else {
                    logStore.updateStatus(logId, SmsLog.Status.FAILED, result.error)
                    Log.e(TAG, "Failed to forward SMS from $sender: ${result.error}")
                }
            } catch (e: Exception) {
                logStore.updateStatus(logId, SmsLog.Status.FAILED, "转发异常: ${e.message}")
                Log.e(TAG, "Exception forwarding SMS", e)
            }
        }
    }

    /**
     * 定时看门狗：每 15 分钟检查一次服务是否存活
     * 使用 setExactAndAllowWhileIdle 确保 Doze 模式下也能触发
     */
    private fun scheduleWatchdog() {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, ForwardService::class.java).apply {
            action = ACTION_WATCHDOG
        }
        val pi = PendingIntent.getForegroundService(
            this, WATCHDOG_REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + WATCHDOG_INTERVAL_MS,
            pi
        )
    }

    private fun cancelWatchdog() {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, ForwardService::class.java).apply {
            action = ACTION_WATCHDOG
        }
        val pi = PendingIntent.getForegroundService(
            this, WATCHDOG_REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pi)
    }

    /**
     * 被划掉后通过 AlarmManager 延迟 3 秒重启服务
     */
    private fun scheduleRestart() {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, ForwardService::class.java)
        val pi = PendingIntent.getForegroundService(
            this, 0, intent,
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + 3000,
            pi
        )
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

    private fun markSmsAsRead(sender: String, timestamp: Long, body: String) {
        try {
            val uri = Telephony.Sms.Inbox.CONTENT_URI
            val projection = arrayOf(Telephony.Sms._ID)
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
                    val values = ContentValues().apply { put(Telephony.Sms.READ, 1) }
                    contentResolver.update(
                        Uri.withAppendedPath(uri, smsId.toString()), values, null, null
                    )
                }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "No permission to mark SMS as read", e)
            logStore.addError("无权限标记短信已读: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Error marking SMS as read", e)
            logStore.addError("标记短信已读异常: ${e.message}")
        }
    }
}
