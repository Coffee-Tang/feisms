package com.feisms.app.model

data class SmsLog(
    val id: Long,
    val timestamp: Long,
    val sender: String,
    val body: String,
    val simSlot: Int,
    val simName: String,
    val status: Status,
    val errorMessage: String? = null
) {
    enum class Status {
        RECEIVED,   // 收到短信
        FORWARDED,  // 转发成功
        FAILED,     // 转发失败
        ERROR,      // 系统异常
        SYSTEM      // 系统事件（启动/停止等）
    }
}
