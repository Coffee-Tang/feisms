package com.feisms.app.model

data class ForwardRule(
    val simSlotIndex: Int,
    val simDisplayName: String,
    val simPhoneNumber: String,
    val webhookUrl: String,
    val enabled: Boolean
)
