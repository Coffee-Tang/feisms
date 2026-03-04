# FeiSMS Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Build an Android app that forwards incoming SMS to Feishu groups via custom bot Webhook, with per-SIM-card routing.

**Architecture:** A statically-registered BroadcastReceiver listens for SMS_RECEIVED, extracts SMS content and SIM slot info, then hands off to a Foreground Service that matches the SIM to a user-configured ForwardRule and POSTs a card message to the Feishu Webhook URL via OkHttp.

**Tech Stack:** Kotlin, Android SDK (minSdk 26), Jetpack Compose + Material 3, OkHttp, Gson, SharedPreferences

---

### Task 1: Project Scaffolding

**Files:**
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts` (project-level)
- Create: `app/build.gradle.kts`
- Create: `gradle.properties`
- Create: `gradle/wrapper/gradle-wrapper.properties`
- Create: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/com/feisms/app/MainActivity.kt` (placeholder)

**Step 1: Create Gradle wrapper**

Run:
```bash
# Download gradle wrapper (requires gradle installed, or create manually)
mkdir -p gradle/wrapper
```

Create `gradle/wrapper/gradle-wrapper.properties`:
```properties
distributionBase=GRADLE_USER_HOME
distributionPath=wrapper/dists
distributionUrl=https\://services.gradle.org/distributions/gradle-8.9-bin.zip
zipStoreBase=GRADLE_USER_HOME
zipStorePath=wrapper/dists
```

**Step 2: Create settings.gradle.kts**

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "FeiSMS"
include(":app")
```

**Step 3: Create project-level build.gradle.kts**

```kotlin
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.1.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0" apply false
}
```

**Step 4: Create app/build.gradle.kts**

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.feisms.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.feisms.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    // Compose
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.9.3")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Core
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")

    // Network
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // JSON
    implementation("com.google.code.gson:gson:2.11.0")

    // Test
    testImplementation("junit:junit:4.13.2")
}
```

**Step 5: Create gradle.properties**

```properties
org.gradle.jvmargs=-Xmx2048m
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
```

**Step 6: Create AndroidManifest.xml**

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.RECEIVE_SMS" />
    <uses-permission android:name="android.permission.READ_PHONE_STATE" />
    <uses-permission android:name="android.permission.READ_PHONE_NUMBERS" />
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

    <application
        android:name=".FeiSmsApp"
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="FeiSMS"
        android:supportsRtl="true"
        android:theme="@style/Theme.Material3.DynamicColors.DayNight">

        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:theme="@style/Theme.Material3.DynamicColors.DayNight">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <receiver
            android:name=".SmsReceiver"
            android:exported="true"
            android:permission="android.permission.BROADCAST_SMS">
            <intent-filter android:priority="999">
                <action android:name="android.provider.Telephony.SMS_RECEIVED" />
            </intent-filter>
        </receiver>

        <receiver
            android:name=".BootReceiver"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
            </intent-filter>
        </receiver>

        <service
            android:name=".ForwardService"
            android:foregroundServiceType="specialUse"
            android:exported="false" />

    </application>
</manifest>
```

**Step 7: Create placeholder MainActivity.kt**

Create `app/src/main/java/com/feisms/app/MainActivity.kt`:
```kotlin
package com.feisms.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Text("FeiSMS")
        }
    }
}
```

Create `app/src/main/java/com/feisms/app/FeiSmsApp.kt`:
```kotlin
package com.feisms.app

import android.app.Application

class FeiSmsApp : Application()
```

**Step 8: Commit**

```bash
git add -A
git commit -m "feat: scaffold Android project with Gradle, manifest, and dependencies"
```

---

### Task 2: Data Model - ForwardRule

**Files:**
- Create: `app/src/main/java/com/feisms/app/model/ForwardRule.kt`
- Create: `app/src/test/java/com/feisms/app/model/ForwardRuleTest.kt`

**Step 1: Write the test**

Create `app/src/test/java/com/feisms/app/model/ForwardRuleTest.kt`:
```kotlin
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
```

**Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.feisms.app.model.ForwardRuleTest"`
Expected: FAIL - class not found

**Step 3: Write implementation**

Create `app/src/main/java/com/feisms/app/model/ForwardRule.kt`:
```kotlin
package com.feisms.app.model

data class ForwardRule(
    val simSlotIndex: Int,
    val simDisplayName: String,
    val simPhoneNumber: String,
    val webhookUrl: String,
    val enabled: Boolean
)
```

**Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.feisms.app.model.ForwardRuleTest"`
Expected: PASS

**Step 5: Commit**

```bash
git add app/src/main/java/com/feisms/app/model/ForwardRule.kt app/src/test/java/com/feisms/app/model/ForwardRuleTest.kt
git commit -m "feat: add ForwardRule data model with serialization tests"
```

---

### Task 3: ConfigStore - SharedPreferences Wrapper

**Files:**
- Create: `app/src/main/java/com/feisms/app/data/ConfigStore.kt`
- Create: `app/src/test/java/com/feisms/app/data/ConfigStoreTest.kt`

**Step 1: Write the test**

Create `app/src/test/java/com/feisms/app/data/ConfigStoreTest.kt`:
```kotlin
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
```

**Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.feisms.app.data.ConfigStoreTest"`
Expected: FAIL - class not found

**Step 3: Write implementation**

Create `app/src/main/java/com/feisms/app/data/ConfigStore.kt`:
```kotlin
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

    fun findRuleForSim(simSlotIndex: Int): ForwardRule? {
        return rules.firstOrNull { it.simSlotIndex == simSlotIndex && it.enabled }
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.feisms.app.data.ConfigStoreTest"`
Expected: PASS

**Step 5: Commit**

```bash
git add app/src/main/java/com/feisms/app/data/ConfigStore.kt app/src/test/java/com/feisms/app/data/ConfigStoreTest.kt
git commit -m "feat: add ConfigStore for SharedPreferences-based rule storage"
```

---

### Task 4: FeishuClient - Webhook API Caller

**Files:**
- Create: `app/src/main/java/com/feisms/app/network/FeishuClient.kt`
- Create: `app/src/test/java/com/feisms/app/network/FeishuClientTest.kt`

**Step 1: Write the test**

Create `app/src/test/java/com/feisms/app/network/FeishuClientTest.kt`:
```kotlin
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
        // Should be valid JSON - Gson handles escaping
        assertTrue(json.contains("has \\\"quotes\\\""))
    }

    @Test
    fun `simSlot converts to display number correctly`() {
        val json0 = FeishuClient.buildCardJson("SIM", 0, "", "", "", "")
        val json1 = FeishuClient.buildCardJson("SIM", 1, "", "", "", "")
        assertTrue(json0.contains("卡1"))
        assertTrue(json1.contains("卡2"))
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "com.feisms.app.network.FeishuClientTest"`
Expected: FAIL - class not found

**Step 3: Write implementation**

Create `app/src/main/java/com/feisms/app/network/FeishuClient.kt`:
```kotlin
package com.feisms.app.network

import com.google.gson.Gson
import com.google.gson.JsonObject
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
    private val gson = Gson()

    fun buildCardJson(
        simName: String,
        simSlot: Int,
        phoneNumber: String,
        sender: String,
        time: String,
        body: String
    ): String {
        val displaySlot = "卡${simSlot + 1}"
        // Use Gson to build JSON safely (handles escaping)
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

    /**
     * Send card message to Feishu webhook.
     * @return true if successful, false otherwise.
     */
    fun send(webhookUrl: String, cardJson: String): Boolean {
        val requestBody = cardJson.toRequestBody(JSON_MEDIA)
        val request = Request.Builder()
            .url(webhookUrl)
            .post(requestBody)
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                response.isSuccessful
            }
        } catch (e: IOException) {
            false
        }
    }

    /**
     * Send with retry.
     * @return true if any attempt succeeds.
     */
    fun sendWithRetry(webhookUrl: String, cardJson: String, maxRetries: Int = 3, retryDelayMs: Long = 5000): Boolean {
        repeat(maxRetries) { attempt ->
            if (send(webhookUrl, cardJson)) return true
            if (attempt < maxRetries - 1) {
                Thread.sleep(retryDelayMs)
            }
        }
        return false
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest --tests "com.feisms.app.network.FeishuClientTest"`
Expected: PASS

**Step 5: Commit**

```bash
git add app/src/main/java/com/feisms/app/network/FeishuClient.kt app/src/test/java/com/feisms/app/network/FeishuClientTest.kt
git commit -m "feat: add FeishuClient with card message builder and retry logic"
```

---

### Task 5: SmsReceiver - BroadcastReceiver

**Files:**
- Create: `app/src/main/java/com/feisms/app/SmsReceiver.kt`

**Step 1: Write implementation**

> Note: BroadcastReceiver depends on Android framework and is best tested on-device.

Create `app/src/main/java/com/feisms/app/SmsReceiver.kt`:
```kotlin
package com.feisms.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.telephony.SubscriptionManager

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        // Extract SIM slot index
        val simSlot = intent.getIntExtra("android.telephony.extra.SLOT_INDEX",
            intent.getIntExtra("slot", 0))

        // Combine multi-part SMS
        val sender = messages[0].originatingAddress ?: "unknown"
        val body = messages.joinToString("") { it.messageBody ?: "" }
        val timestamp = messages[0].timestampMillis

        // Start ForwardService to handle the forwarding
        val serviceIntent = Intent(context, ForwardService::class.java).apply {
            putExtra(ForwardService.EXTRA_SENDER, sender)
            putExtra(ForwardService.EXTRA_BODY, body)
            putExtra(ForwardService.EXTRA_TIMESTAMP, timestamp)
            putExtra(ForwardService.EXTRA_SIM_SLOT, simSlot)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }
    }
}
```

**Step 2: Commit**

```bash
git add app/src/main/java/com/feisms/app/SmsReceiver.kt
git commit -m "feat: add SmsReceiver to listen for incoming SMS"
```

---

### Task 6: ForwardService - Foreground Service

**Files:**
- Create: `app/src/main/java/com/feisms/app/ForwardService.kt`

**Step 1: Write implementation**

Create `app/src/main/java/com/feisms/app/ForwardService.kt`:
```kotlin
package com.feisms.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.feisms.app.data.ConfigStore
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

        private const val CHANNEL_ID = "feisms_forward_channel"
        private const val NOTIFICATION_ID = 1
        private const val TAG = "ForwardService"
    }

    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var configStore: ConfigStore

    override fun onCreate() {
        super.onCreate()
        configStore = ConfigStore(this)
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.let { handleSmsForward(it) }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun handleSmsForward(intent: Intent) {
        val sender = intent.getStringExtra(EXTRA_SENDER) ?: return
        val body = intent.getStringExtra(EXTRA_BODY) ?: return
        val timestamp = intent.getLongExtra(EXTRA_TIMESTAMP, System.currentTimeMillis())
        val simSlot = intent.getIntExtra(EXTRA_SIM_SLOT, 0)

        if (!configStore.globalEnabled) return

        val rule = configStore.findRuleForSim(simSlot) ?: return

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
            val success = FeishuClient.sendWithRetry(rule.webhookUrl, cardJson)
            if (!success) {
                Log.e(TAG, "Failed to forward SMS from $sender via SIM slot $simSlot")
            }
        }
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
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }
}
```

**Step 2: Commit**

```bash
git add app/src/main/java/com/feisms/app/ForwardService.kt
git commit -m "feat: add ForwardService with foreground notification and retry logic"
```

---

### Task 7: BootReceiver

**Files:**
- Create: `app/src/main/java/com/feisms/app/BootReceiver.kt`

**Step 1: Write implementation**

Create `app/src/main/java/com/feisms/app/BootReceiver.kt`:
```kotlin
package com.feisms.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.feisms.app.data.ConfigStore

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val configStore = ConfigStore(context)
        if (configStore.globalEnabled) {
            val serviceIntent = Intent(context, ForwardService::class.java)
            context.startForegroundService(serviceIntent)
        }
    }
}
```

**Step 2: Commit**

```bash
git add app/src/main/java/com/feisms/app/BootReceiver.kt
git commit -m "feat: add BootReceiver for auto-start on device boot"
```

---

### Task 8: MainActivity UI - Jetpack Compose

**Files:**
- Modify: `app/src/main/java/com/feisms/app/MainActivity.kt`

**Step 1: Write implementation**

Replace `app/src/main/java/com/feisms/app/MainActivity.kt`:
```kotlin
package com.feisms.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.telephony.SubscriptionManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.feisms.app.data.ConfigStore
import com.feisms.app.model.ForwardRule
import com.feisms.app.network.FeishuClient
import java.text.SimpleDateFormat
import java.util.*
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {

    private lateinit var configStore: ConfigStore

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        if (!allGranted) {
            Toast.makeText(this, "需要授予权限才能正常工作", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configStore = ConfigStore(this)
        requestPermissions()

        setContent {
            MaterialTheme {
                FeiSmsScreen(configStore = configStore)
            }
        }
    }

    private fun requestPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.READ_PHONE_STATE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            permissions.add(Manifest.permission.READ_PHONE_NUMBERS)
        }
        val needed = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeiSmsScreen(configStore: ConfigStore) {
    val context = LocalContext.current
    var globalEnabled by remember { mutableStateOf(configStore.globalEnabled) }
    var rules by remember { mutableStateOf(configStore.rules) }
    val scrollState = rememberScrollState()

    // Detect SIM cards
    val simCards = remember { detectSimCards(context) }

    // Initialize rules for detected SIM cards if empty
    LaunchedEffect(simCards) {
        if (rules.isEmpty() && simCards.isNotEmpty()) {
            rules = simCards.map { (slot, name) ->
                ForwardRule(slot, name, "", "", false)
            }
            configStore.rules = rules
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("FeiSMS 短信转发") })
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(scrollState)
        ) {
            // Global switch
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("启用短信转发", style = MaterialTheme.typography.titleMedium)
                    Switch(
                        checked = globalEnabled,
                        onCheckedChange = {
                            globalEnabled = it
                            configStore.globalEnabled = it
                            if (it) {
                                context.startForegroundService(
                                    Intent(context, ForwardService::class.java)
                                )
                            } else {
                                context.stopService(
                                    Intent(context, ForwardService::class.java)
                                )
                            }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // SIM card rules
            rules.forEachIndexed { index, rule ->
                SimRuleCard(
                    rule = rule,
                    onUpdate = { updated ->
                        rules = rules.toMutableList().also { it[index] = updated }
                        configStore.rules = rules
                    },
                    onTest = { testRule ->
                        thread {
                            val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                                .format(Date())
                            val json = FeishuClient.buildCardJson(
                                simName = testRule.simDisplayName,
                                simSlot = testRule.simSlotIndex,
                                phoneNumber = testRule.simPhoneNumber,
                                sender = "FeiSMS 测试",
                                time = timeStr,
                                body = "这是一条测试消息，说明配置成功！"
                            )
                            val ok = FeishuClient.send(testRule.webhookUrl, json)
                            (context as? ComponentActivity)?.runOnUiThread {
                                Toast.makeText(
                                    context,
                                    if (ok) "发送成功！" else "发送失败，请检查 Webhook URL",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Service status
            Spacer(modifier = Modifier.height(16.dp))
            val statusText = if (globalEnabled) "✅ 服务运行中" else "⏹ 服务已停止"
            Text(
                text = "服务状态: $statusText",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SimRuleCard(
    rule: ForwardRule,
    onUpdate: (ForwardRule) -> Unit,
    onTest: (ForwardRule) -> Unit
) {
    var phoneNumber by remember(rule) { mutableStateOf(rule.simPhoneNumber) }
    var webhookUrl by remember(rule) { mutableStateOf(rule.webhookUrl) }
    var enabled by remember(rule) { mutableStateOf(rule.enabled) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "SIM ${rule.simSlotIndex + 1} - ${rule.simDisplayName}",
                    style = MaterialTheme.typography.titleSmall
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        onUpdate(rule.copy(enabled = it))
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = phoneNumber,
                onValueChange = {
                    phoneNumber = it
                    onUpdate(rule.copy(simPhoneNumber = it))
                },
                label = { Text("手机号") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = webhookUrl,
                onValueChange = {
                    webhookUrl = it
                    onUpdate(rule.copy(webhookUrl = it))
                },
                label = { Text("飞书 Webhook URL") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = { onTest(rule.copy(simPhoneNumber = phoneNumber, webhookUrl = webhookUrl)) },
                enabled = webhookUrl.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("发送测试消息")
            }
        }
    }
}

private fun detectSimCards(context: android.content.Context): List<Pair<Int, String>> {
    return try {
        val subscriptionManager = context.getSystemService(SubscriptionManager::class.java)
        val subs = subscriptionManager?.activeSubscriptionInfoList ?: emptyList()
        subs.map { info ->
            info.simSlotIndex to (info.carrierName?.toString() ?: "SIM ${info.simSlotIndex + 1}")
        }
    } catch (e: SecurityException) {
        // Permission not granted yet
        listOf(0 to "SIM 1", 1 to "SIM 2")
    }
}
```

**Step 2: Commit**

```bash
git add app/src/main/java/com/feisms/app/MainActivity.kt
git commit -m "feat: add Jetpack Compose UI with SIM card config, test button, and service toggle"
```

---

### Task 9: Build Verification

**Step 1: Verify the project compiles**

Run: `./gradlew :app:assembleDebug`
Expected: BUILD SUCCESSFUL

**Step 2: Run all unit tests**

Run: `./gradlew :app:testDebugUnitTest`
Expected: All tests pass

**Step 3: Fix any compilation errors**

If there are errors, fix them and re-run.

**Step 4: Commit any fixes**

```bash
git add -A
git commit -m "fix: resolve build issues"
```

---

### Task 10: BatteryMonitor - 低电量通知

**Files:**
- Create: `app/src/main/java/com/feisms/app/BatteryMonitor.kt`
- Modify: `app/src/main/java/com/feisms/app/ForwardService.kt`
- Modify: `app/src/main/java/com/feisms/app/data/ConfigStore.kt`
- Modify: `app/src/main/java/com/feisms/app/network/FeishuClient.kt`
- Modify: `app/src/main/java/com/feisms/app/MainActivity.kt`

**Step 1: Add battery alert webhook config to ConfigStore**

Add to `ConfigStore.kt`:
```kotlin
private const val KEY_BATTERY_WEBHOOK = "battery_webhook_url"
private const val KEY_BATTERY_ALERT_ENABLED = "battery_alert_enabled"

var batteryWebhookUrl: String
    get() = prefs.getString(KEY_BATTERY_WEBHOOK, "") ?: ""
    set(value) = prefs.edit().putString(KEY_BATTERY_WEBHOOK, value).apply()

var batteryAlertEnabled: Boolean
    get() = prefs.getBoolean(KEY_BATTERY_ALERT_ENABLED, false)
    set(value) = prefs.edit().putBoolean(KEY_BATTERY_ALERT_ENABLED, value).apply()
```

**Step 2: Add battery alert card builder to FeishuClient**

Add to `FeishuClient.kt`:
```kotlin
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
```

**Step 3: Create BatteryMonitor**

Create `app/src/main/java/com/feisms/app/BatteryMonitor.kt`:
```kotlin
package com.feisms.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.feisms.app.data.ConfigStore
import com.feisms.app.network.FeishuClient
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class BatteryMonitor(private val context: Context) {

    private val executor = Executors.newSingleThreadExecutor()
    private val alertSent = AtomicBoolean(false)

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
            val percentage = (level * 100) / scale
            val isCharging = plugged != 0

            if (isCharging) {
                alertSent.set(false)
                return
            }

            if (percentage <= 20 && !alertSent.getAndSet(true)) {
                sendBatteryAlert(percentage)
            }
        }
    }

    fun start() {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        context.registerReceiver(batteryReceiver, filter)
    }

    fun stop() {
        try { context.unregisterReceiver(batteryReceiver) } catch (_: Exception) {}
    }

    private fun sendBatteryAlert(level: Int) {
        val configStore = ConfigStore(context)
        if (!configStore.batteryAlertEnabled) return
        val webhookUrl = configStore.batteryWebhookUrl
        if (webhookUrl.isBlank()) return

        val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val json = FeishuClient.buildBatteryAlertJson(level, timeStr)

        executor.execute {
            FeishuClient.sendWithRetry(webhookUrl, json)
        }
    }
}
```

**Step 4: Register BatteryMonitor in ForwardService**

Add to `ForwardService.kt` in `onCreate()`:
```kotlin
private lateinit var batteryMonitor: BatteryMonitor

override fun onCreate() {
    super.onCreate()
    configStore = ConfigStore(this)
    createNotificationChannel()
    startForeground(NOTIFICATION_ID, buildNotification())
    batteryMonitor = BatteryMonitor(this)
    batteryMonitor.start()
}

override fun onDestroy() {
    super.onDestroy()
    batteryMonitor.stop()
}
```

**Step 5: Add battery config UI to MainActivity**

在 SIM 卡列表下方，服务状态上方添加电池告警配置卡片：
```kotlin
// Battery alert config
Card(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("低电量告警（<20%未充电）", style = MaterialTheme.typography.titleSmall)
            Switch(
                checked = batteryAlertEnabled,
                onCheckedChange = {
                    batteryAlertEnabled = it
                    configStore.batteryAlertEnabled = it
                }
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = batteryWebhookUrl,
            onValueChange = {
                batteryWebhookUrl = it
                configStore.batteryWebhookUrl = it
            },
            label = { Text("低电量告警 Webhook URL") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
    }
}
```

**Step 6: Commit**

```bash
git add -A
git commit -m "feat: add battery monitor with low-battery alert to Feishu"
```

---

### Task Summary

| Task | Component | Description |
|------|-----------|-------------|
| 1 | Scaffolding | Gradle, manifest, dependencies |
| 2 | ForwardRule | Data model with serialization |
| 3 | ConfigStore | SharedPreferences wrapper |
| 4 | FeishuClient | Webhook card message builder + HTTP sender |
| 5 | SmsReceiver | BroadcastReceiver for SMS_RECEIVED |
| 6 | ForwardService | Foreground Service with notification |
| 7 | BootReceiver | Auto-start on boot |
| 8 | MainActivity | Jetpack Compose config UI |
| 9 | Build | Compilation and test verification |
| 10 | BatteryMonitor | Low battery (<20%, unplugged) alert to Feishu with red card |
