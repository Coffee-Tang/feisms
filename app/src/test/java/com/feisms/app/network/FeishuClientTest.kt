package com.feisms.app.network

import org.junit.Assert.*
import org.junit.Test

class FeishuClientTest {

    @Test
    fun `buildCardJson contains all required fields`() {
        val json = FeishuClient.buildCardJson(
            simName = "中国移动",
            simSlot = 0,
            phoneNumber = "13800001234",
            sender = "10086",
            time = "2026-03-05 10:30",
            body = "验证码123456"
        )
        assertTrue(json.contains("\"msg_type\":\"interactive\""))
        assertTrue(json.contains("中国移动"))
        assertTrue(json.contains("卡1"))
        assertTrue(json.contains("13800001234"))
        assertTrue(json.contains("10086"))
        assertTrue(json.contains("2026-03-05 10:30"))
        assertTrue(json.contains("验证码123456"))
    }

    @Test
    fun `buildCardJson escapes special characters in body`() {
        val json = FeishuClient.buildCardJson(
            simName = "SIM",
            simSlot = 0,
            phoneNumber = "138",
            sender = "test",
            time = "2026-01-01 00:00",
            body = "has \"quotes\" and \\backslash"
        )
        assertTrue(json.contains("has \\\"quotes\\\""))
    }

    @Test
    fun `simSlot converts to display number correctly`() {
        val json0 = FeishuClient.buildCardJson("SIM", 0, "", "", "", "")
        val json1 = FeishuClient.buildCardJson("SIM", 1, "", "", "", "")
        assertTrue(json0.contains("卡1"))
        assertTrue(json1.contains("卡2"))
    }

    @Test
    fun `buildBatteryAlertJson contains battery level and red template`() {
        val json = FeishuClient.buildBatteryAlertJson(18, "2026-03-05 10:30")
        assertTrue(json.contains("\"template\":\"red\""))
        assertTrue(json.contains("18%"))
        assertTrue(json.contains("低电量警告"))
        assertTrue(json.contains("2026-03-05 10:30"))
    }
}
