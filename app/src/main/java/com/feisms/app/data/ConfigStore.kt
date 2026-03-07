package com.feisms.app.data

import android.content.Context
import android.content.SharedPreferences
import com.feisms.app.model.ForwardRule
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class ConfigStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("feisms_config", Context.MODE_PRIVATE)
    private val gson = Gson()

    companion object {
        private const val KEY_GLOBAL_ENABLED = "global_enabled"
        private const val KEY_RULES = "rules"
        private const val KEY_BATTERY_WEBHOOK = "battery_webhook_url"
        private const val KEY_BATTERY_ALERT_ENABLED = "battery_alert_enabled"

        fun serializeRules(rules: List<ForwardRule>): String = Gson().toJson(rules)

        fun deserializeRules(json: String?): List<ForwardRule> {
            if (json.isNullOrEmpty()) return emptyList()
            val type = object : TypeToken<List<ForwardRule>>() {}.type
            return Gson().fromJson(json, type)
        }
    }

    var globalEnabled: Boolean
        get() = prefs.getBoolean(KEY_GLOBAL_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_GLOBAL_ENABLED, value).apply()

    var rules: List<ForwardRule>
        get() = deserializeRules(prefs.getString(KEY_RULES, null))
        set(value) = prefs.edit().putString(KEY_RULES, serializeRules(value)).apply()

    var batteryWebhookUrl: String
        get() = prefs.getString(KEY_BATTERY_WEBHOOK, "") ?: ""
        set(value) = prefs.edit().putString(KEY_BATTERY_WEBHOOK, value).apply()

    var batteryAlertEnabled: Boolean
        get() = prefs.getBoolean(KEY_BATTERY_ALERT_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_BATTERY_ALERT_ENABLED, value).apply()

    fun findRuleForSim(simSlotIndex: Int): ForwardRule? {
        return rules.firstOrNull { it.simSlotIndex == simSlotIndex && it.enabled }
    }

    /**
     * 导出配置为 JSON 字符串
     */
    fun exportConfig(): String {
        val config = mapOf(
            KEY_GLOBAL_ENABLED to globalEnabled,
            KEY_RULES to rules,
            KEY_BATTERY_WEBHOOK to batteryWebhookUrl,
            KEY_BATTERY_ALERT_ENABLED to batteryAlertEnabled
        )
        return gson.toJson(config)
    }

    /**
     * 从 JSON 字符串导入配置
     */
    fun importConfig(json: String): Boolean {
        return try {
            val type = object : TypeToken<Map<String, Any>>() {}.type
            val config: Map<String, Any> = gson.fromJson(json, type)

            prefs.edit().apply {
                config[KEY_GLOBAL_ENABLED]?.let { putBoolean(KEY_GLOBAL_ENABLED, it as Boolean) }
                config[KEY_RULES]?.let { putString(KEY_RULES, gson.toJson(it)) }
                config[KEY_BATTERY_WEBHOOK]?.let { putString(KEY_BATTERY_WEBHOOK, it as String) }
                config[KEY_BATTERY_ALERT_ENABLED]?.let { putBoolean(KEY_BATTERY_ALERT_ENABLED, it as Boolean) }
            }.apply()
            true
        } catch (e: Exception) {
            false
        }
    }
}
