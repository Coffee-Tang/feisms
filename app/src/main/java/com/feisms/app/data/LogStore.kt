package com.feisms.app.data

import android.content.Context
import android.content.SharedPreferences
import com.feisms.app.model.SmsLog
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.atomic.AtomicLong

class LogStore private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("feisms_logs", Context.MODE_PRIVATE)
    private val gson = Gson()

    private val _logs = MutableStateFlow(loadLogs())
    val logs: StateFlow<List<SmsLog>> = _logs

    private val idCounter = AtomicLong(System.currentTimeMillis())

    companion object {
        private const val KEY_LOGS = "sms_logs"
        private const val MAX_LOGS = 200

        @Volatile
        private var instance: LogStore? = null

        fun getInstance(context: Context): LogStore {
            return instance ?: synchronized(this) {
                instance ?: LogStore(context.applicationContext).also { instance = it }
            }
        }
    }

    fun nextId(): Long = idCounter.getAndIncrement()

    @Synchronized
    fun addLog(log: SmsLog) {
        val current = _logs.value.toMutableList()
        current.add(0, log)
        if (current.size > MAX_LOGS) {
            current.subList(MAX_LOGS, current.size).clear()
        }
        saveLogs(current)
        _logs.value = current
    }

    @Synchronized
    fun updateStatus(id: Long, status: SmsLog.Status, errorMessage: String? = null) {
        val current = _logs.value.toMutableList()
        val index = current.indexOfFirst { it.id == id }
        if (index >= 0) {
            current[index] = current[index].copy(status = status, errorMessage = errorMessage)
            saveLogs(current)
            _logs.value = current
        }
    }

    fun addError(message: String) {
        addSystemLog(message, SmsLog.Status.ERROR)
    }

    fun addSystemEvent(message: String) {
        addSystemLog(message, SmsLog.Status.SYSTEM)
    }

    private fun addSystemLog(message: String, status: SmsLog.Status) {
        val log = SmsLog(
            id = nextId(),
            timestamp = System.currentTimeMillis(),
            sender = "",
            body = message,
            simSlot = -1,
            simName = "",
            status = status,
            errorMessage = if (status == SmsLog.Status.ERROR) message else null
        )
        addLog(log)
    }

    @Synchronized
    fun clearLogs() {
        prefs.edit().remove(KEY_LOGS).apply()
        _logs.value = emptyList()
    }

    private fun loadLogs(): List<SmsLog> {
        val json = prefs.getString(KEY_LOGS, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<SmsLog>>() {}.type
            gson.fromJson(json, type)
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveLogs(logs: List<SmsLog>) {
        prefs.edit().putString(KEY_LOGS, gson.toJson(logs)).apply()
    }
}
