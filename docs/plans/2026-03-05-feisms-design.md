# FeiSMS 设计文档

## 概述

FeiSMS 是一个 Android 应用，当手机收到短信时，自动将短信内容通过飞书自定义机器人 Webhook 转发到指定的飞书群。支持多 SIM 卡手机，不同 SIM 卡可以转发到不同的飞书群。

## 技术选型

- **平台**: Android 原生
- **语言**: Kotlin
- **UI 框架**: Jetpack Compose + Material 3
- **网络请求**: OkHttp
- **架构**: 手机端直接调用飞书 Webhook API，无后端服务器
- **方案**: BroadcastReceiver + Foreground Service

## 整体架构

```
SmsReceiver (BroadcastReceiver, 监听 SMS_RECEIVED)
    │
    ▼
ForwardService (Foreground Service)
    │  读取 ConfigStore 匹配 SIM 卡规则
    │
    ▼  HTTP POST
飞书 Webhook API (自定义机器人)
```

### 核心组件

| 组件 | 职责 |
|------|------|
| **SmsReceiver** | BroadcastReceiver，监听 `SMS_RECEIVED`，提取短信内容和 SIM 卡信息 |
| **ForwardService** | Foreground Service，负责调用飞书 Webhook 发送消息，处理失败重试 |
| **ConfigStore** | 基于 SharedPreferences，存储 Webhook URL、SIM 卡与群的映射关系、转发开关 |
| **MainActivity** | Jetpack Compose 配置界面，管理上述设置 |
| **BootReceiver** | 开机自启动，恢复 ForwardService |

## 数据模型

### 转发规则

```kotlin
data class ForwardRule(
    val simSlotIndex: Int,        // SIM 卡槽位 (0, 1, ...)
    val simDisplayName: String,   // SIM 卡显示名称（如"中国移动"）
    val simPhoneNumber: String,   // 用户手动填写的手机号
    val webhookUrl: String,       // 飞书 Webhook URL
    val enabled: Boolean          // 是否启用
)
```

### 配置存储 (SharedPreferences)

```json
{
  "global_enabled": true,
  "rules": [
    {
      "simSlotIndex": 0,
      "simDisplayName": "中国移动",
      "simPhoneNumber": "138xxxx1234",
      "webhookUrl": "https://open.feishu.cn/open-apis/bot/v2/hook/xxx-111",
      "enabled": true
    },
    {
      "simSlotIndex": 1,
      "simDisplayName": "中国联通",
      "simPhoneNumber": "186xxxx5678",
      "webhookUrl": "https://open.feishu.cn/open-apis/bot/v2/hook/xxx-222",
      "enabled": true
    }
  ]
}
```

## 飞书消息格式（卡片消息）

```json
{
  "msg_type": "interactive",
  "card": {
    "header": {
      "title": { "tag": "plain_text", "content": "📱 新短信通知" },
      "template": "blue"
    },
    "elements": [
      {
        "tag": "div",
        "fields": [
          { "is_short": true, "text": { "tag": "lark_md", "content": "**SIM卡：**\n中国移动 (卡1)" } },
          { "is_short": true, "text": { "tag": "lark_md", "content": "**接收号码：**\n138xxxx1234" } },
          { "is_short": true, "text": { "tag": "lark_md", "content": "**发送者：**\n10086" } },
          { "is_short": true, "text": { "tag": "lark_md", "content": "**时间：**\n2026-03-04 23:50" } }
        ]
      },
      { "tag": "hr" },
      {
        "tag": "div",
        "text": { "tag": "lark_md", "content": "短信正文内容" }
      }
    ]
  }
}
```

## UI 设计

单页面 MainActivity：

- **总开关**: 控制 Foreground Service 的启停
- **SIM 卡列表**: 自动检测 SIM 卡，每张卡一个配置区域
  - 手机号输入框（手动填写）
  - Webhook URL 输入框
  - 单独启用开关
- **测试按钮**: 发送测试消息验证配置
- **服务状态**: 显示当前运行状态

## 权限

| 权限 | 用途 | 类型 |
|------|------|------|
| `RECEIVE_SMS` | 监听短信 | 危险权限，运行时申请 |
| `READ_PHONE_STATE` | 获取 SIM 卡信息 | 危险权限，运行时申请 |
| `READ_PHONE_NUMBERS` | Android 13+ 读取号码 | 危险权限，运行时申请 |
| `FOREGROUND_SERVICE` | 前台服务 | 普通权限 |
| `INTERNET` | 调用飞书 API | 普通权限 |
| `RECEIVE_BOOT_COMPLETED` | 开机自启动 | 普通权限 |
| `POST_NOTIFICATIONS` | Android 13+ 显示通知 | 运行时申请 |

## 低电量告警

当手机**未接电源**且**电量低于 20%** 时，发送一条飞书卡片通知。使用**红色 (red)** 卡片头以区分普通短信通知（蓝色）。
- 通过 `ACTION_BATTERY_CHANGED` BroadcastReceiver 监听电池状态
- 每次低电量只告警一次，充电后重置
- 告警 Webhook URL 可单独配置

### 卡片颜色

| 消息类型 | 卡片颜色 |
|----------|----------|
| 短信通知 | 蓝色 (blue) |
| 低电量告警 | 红色 (red) |

## 后台保活

- **Foreground Service + 常驻通知**: Android 8.0+ 后台运行标准方案
- **START_STICKY**: Service 被杀后自动重启
- **BOOT_COMPLETED**: 开机自动恢复服务
- **SmsReceiver 静态注册**: 即使进程被杀，收到短信仍能被唤醒

## 失败处理

短信转发失败时最多重试 3 次，间隔 5 秒。仍失败则放弃并记录日志。
