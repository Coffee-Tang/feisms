package com.feisms.app.network

import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

object FeishuClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    val gson = Gson()

    fun buildCardJson(
        simName: String,
        simSlot: Int,
        phoneNumber: String,
        sender: String,
        time: String,
        body: String
    ): String {
        val displaySlot = "卡${simSlot + 1}"
        val card = mapOf(
            "msg_type" to "interactive",
            "card" to mapOf(
                "header" to mapOf(
                    "title" to mapOf("tag" to "plain_text", "content" to "\uD83D\uDCF1 新短信通知"),
                    "template" to "blue"
                ),
                "elements" to listOf(
                    mapOf(
                        "tag" to "div",
                        "fields" to listOf(
                            mapOf("is_short" to true, "text" to mapOf("tag" to "lark_md", "content" to "**SIM卡：**\n$simName ($displaySlot)")),
                            mapOf("is_short" to true, "text" to mapOf("tag" to "lark_md", "content" to "**接收号码：**\n$phoneNumber")),
                            mapOf("is_short" to true, "text" to mapOf("tag" to "lark_md", "content" to "**发送者：**\n$sender")),
                            mapOf("is_short" to true, "text" to mapOf("tag" to "lark_md", "content" to "**时间：**\n$time"))
                        )
                    ),
                    mapOf("tag" to "hr"),
                    mapOf(
                        "tag" to "div",
                        "text" to mapOf("tag" to "lark_md", "content" to body)
                    )
                )
            )
        )
        return gson.toJson(card)
    }

    fun buildBatteryAlertJson(batteryLevel: Int, time: String): String {
        val card = mapOf(
            "msg_type" to "interactive",
            "card" to mapOf(
                "header" to mapOf(
                    "title" to mapOf("tag" to "plain_text", "content" to "\uD83D\uDD0B 低电量警告"),
                    "template" to "red"
                ),
                "elements" to listOf(
                    mapOf(
                        "tag" to "div",
                        "fields" to listOf(
                            mapOf("is_short" to true, "text" to mapOf("tag" to "lark_md", "content" to "**电量：**\n${batteryLevel}%")),
                            mapOf("is_short" to true, "text" to mapOf("tag" to "lark_md", "content" to "**时间：**\n$time"))
                        )
                    ),
                    mapOf("tag" to "hr"),
                    mapOf(
                        "tag" to "div",
                        "text" to mapOf("tag" to "lark_md", "content" to "手机未接电源，电量低于 20%，请及时充电以确保短信转发服务正常运行。")
                    )
                )
            )
        )
        return gson.toJson(card)
    }

    data class SendResult(val success: Boolean, val error: String? = null)

    fun send(webhookUrl: String, cardJson: String): Boolean {
        return sendWithDetail(webhookUrl, cardJson).success
    }

    fun sendWithDetail(webhookUrl: String, cardJson: String): SendResult {
        val requestBody = cardJson.toRequestBody(JSON_MEDIA)
        val request = Request.Builder()
            .url(webhookUrl)
            .post(requestBody)
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    SendResult(true)
                } else {
                    SendResult(false, "HTTP ${response.code}: ${response.message}")
                }
            }
        } catch (e: IOException) {
            SendResult(false, "网络异常: ${e.message}")
        }
    }

    fun sendWithRetry(webhookUrl: String, cardJson: String, maxRetries: Int = 3, retryDelayMs: Long = 5000): SendResult {
        var lastResult = SendResult(false, "未执行")
        repeat(maxRetries) { attempt ->
            lastResult = sendWithDetail(webhookUrl, cardJson)
            if (lastResult.success) return lastResult
            if (attempt < maxRetries - 1) {
                Thread.sleep(retryDelayMs)
            }
        }
        return lastResult
    }
}
