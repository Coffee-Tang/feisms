package com.feisms.app.model

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class ForwardRuleTest {

    private val gson = Gson()

    @Test
    fun `ForwardRule serializes to JSON correctly`() {
        val rule = ForwardRule(
            simSlotIndex = 0,
            simDisplayName = "中国移动",
            simPhoneNumber = "13800001234",
            webhookUrl = "https://open.feishu.cn/open-apis/bot/v2/hook/test-hook",
            enabled = true
        )
        val json = gson.toJson(rule)
        val restored = gson.fromJson(json, ForwardRule::class.java)
        assertEquals(rule, restored)
    }

    @Test
    fun `ForwardRule list serializes and deserializes`() {
        val rules = listOf(
            ForwardRule(0, "中国移动", "13800001234", "https://hook1", true),
            ForwardRule(1, "中国联通", "18600005678", "https://hook2", false)
        )
        val json = gson.toJson(rules)
        val type = object : com.google.gson.reflect.TypeToken<List<ForwardRule>>() {}.type
        val restored: List<ForwardRule> = gson.fromJson(json, type)
        assertEquals(2, restored.size)
        assertEquals("中国移动", restored[0].simDisplayName)
        assertEquals(false, restored[1].enabled)
    }
}
