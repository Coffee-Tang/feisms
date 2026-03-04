package com.feisms.app.data

import com.feisms.app.model.ForwardRule
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.junit.Assert.*
import org.junit.Test

class ConfigStoreTest {

    @Test
    fun `serializeRules produces valid JSON`() {
        val rules = listOf(
            ForwardRule(0, "中国移动", "138", "https://hook1", true)
        )
        val json = ConfigStore.serializeRules(rules)
        val type = object : TypeToken<List<ForwardRule>>() {}.type
        val restored: List<ForwardRule> = Gson().fromJson(json, type)
        assertEquals(1, restored.size)
        assertEquals("中国移动", restored[0].simDisplayName)
    }

    @Test
    fun `deserializeRules parses JSON correctly`() {
        val json = """[{"simSlotIndex":1,"simDisplayName":"联通","simPhoneNumber":"186","webhookUrl":"https://h","enabled":false}]"""
        val rules = ConfigStore.deserializeRules(json)
        assertEquals(1, rules.size)
        assertEquals(1, rules[0].simSlotIndex)
        assertEquals(false, rules[0].enabled)
    }

    @Test
    fun `deserializeRules returns empty list for null or empty input`() {
        assertEquals(emptyList<ForwardRule>(), ConfigStore.deserializeRules(null))
        assertEquals(emptyList<ForwardRule>(), ConfigStore.deserializeRules(""))
    }
}
