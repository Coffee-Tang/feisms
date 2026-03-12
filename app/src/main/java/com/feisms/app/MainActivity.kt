package com.feisms.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import java.io.File
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.feisms.app.data.ConfigStore
import com.feisms.app.data.LogStore
import com.feisms.app.model.ForwardRule
import com.feisms.app.model.SmsLog
import com.feisms.app.network.FeishuClient
import java.text.SimpleDateFormat
import java.util.*
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {

    private lateinit var configStore: ConfigStore
    private lateinit var logStore: LogStore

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
        logStore = LogStore.getInstance(this)
        requestPermissions()
        requestBatteryOptimizationExemption()

        setContent {
            MaterialTheme {
                FeiSmsScreen(configStore = configStore, logStore = logStore)
            }
        }
    }

    private fun requestPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.READ_SMS,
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

    /**
     * 请求电池优化豁免，确保锁屏时也能接收短信
     */
    private fun requestBatteryOptimizationExemption() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val powerManager = getSystemService(PowerManager::class.java)
            if (!powerManager.isIgnoringBatteryOptimizations(packageName)) {
                try {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                } catch (e: Exception) {
                    // 如果无法打开设置，引导用户手动设置
                    Toast.makeText(
                        this,
                        "请在设置中关闭电池优化，确保锁屏时也能转发短信",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeiSmsScreen(configStore: ConfigStore, logStore: LogStore) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabTitles = listOf("配置", "日志")

    val context = LocalContext.current
    var globalEnabled by remember { mutableStateOf(configStore.globalEnabled) }
    var rules by remember { mutableStateOf(configStore.rules) }
    var batteryAlertEnabled by remember { mutableStateOf(configStore.batteryAlertEnabled) }
    var batteryWebhookUrl by remember { mutableStateOf(configStore.batteryWebhookUrl) }
    var editMode by remember { mutableStateOf(false) }

    val simCards = remember { detectSimCards(context) }

    LaunchedEffect(simCards) {
        if (rules.isEmpty() && simCards.isNotEmpty()) {
            rules = simCards.map { (slot, name) ->
                ForwardRule(slot, name, "", "", false)
            }
            configStore.rules = rules
        }
    }

    var showMenu by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("FeiSMS 短信转发") },
                actions = {
                    if (selectedTab == 0) {
                        IconButton(onClick = { editMode = !editMode }) {
                            Icon(
                                imageVector = if (editMode) Icons.Default.Lock else Icons.Default.Edit,
                                contentDescription = if (editMode) "锁定" else "编辑",
                                tint = if (editMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, "更多")
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("导出配置") },
                            onClick = {
                                showMenu = false
                                exportConfiguration(context, configStore)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("导入配置") },
                            onClick = {
                                showMenu = false
                                importConfiguration(context, configStore) {
                                    globalEnabled = configStore.globalEnabled
                                    rules = configStore.rules
                                    batteryAlertEnabled = configStore.batteryAlertEnabled
                                    batteryWebhookUrl = configStore.batteryWebhookUrl
                                }
                            }
                        )
                        if (selectedTab == 1) {
                            DropdownMenuItem(
                                text = { Text("清空日志") },
                                onClick = {
                                    showMenu = false
                                    logStore.clearLogs()
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            TabRow(selectedTabIndex = selectedTab) {
                tabTitles.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title) }
                    )
                }
            }

            when (selectedTab) {
                0 -> ConfigContent(
                    configStore = configStore,
                    globalEnabled = globalEnabled,
                    onGlobalEnabledChange = { globalEnabled = it },
                    rules = rules,
                    onRulesChange = { rules = it },
                    batteryAlertEnabled = batteryAlertEnabled,
                    onBatteryAlertEnabledChange = { batteryAlertEnabled = it },
                    batteryWebhookUrl = batteryWebhookUrl,
                    onBatteryWebhookUrlChange = { batteryWebhookUrl = it },
                    editMode = editMode
                )
                1 -> LogContent(logStore = logStore)
            }
        }
    }
}

@Composable
fun ConfigContent(
    configStore: ConfigStore,
    globalEnabled: Boolean,
    onGlobalEnabledChange: (Boolean) -> Unit,
    rules: List<ForwardRule>,
    onRulesChange: (List<ForwardRule>) -> Unit,
    batteryAlertEnabled: Boolean,
    onBatteryAlertEnabledChange: (Boolean) -> Unit,
    batteryWebhookUrl: String,
    onBatteryWebhookUrlChange: (String) -> Unit,
    editMode: Boolean
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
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
                        onGlobalEnabledChange(it)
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
                editMode = editMode,
                onUpdate = { updated ->
                    val newRules = rules.toMutableList().also { it[index] = updated }
                    onRulesChange(newRules)
                    configStore.rules = newRules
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

        // Battery alert config
        Spacer(modifier = Modifier.height(4.dp))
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
                            onBatteryAlertEnabledChange(it)
                            configStore.batteryAlertEnabled = it
                        },
                        enabled = editMode
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = batteryWebhookUrl,
                    onValueChange = {
                        onBatteryWebhookUrlChange(it)
                        configStore.batteryWebhookUrl = it
                    },
                    label = { Text("低电量告警 Webhook URL") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = editMode
                )
            }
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

@Composable
fun LogContent(logStore: LogStore) {
    val logs by logStore.logs.collectAsState()
    val dateFormat = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()) }

    if (logs.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "暂无日志",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(logs, key = { it.id }) { log ->
                LogCard(log = log, dateFormat = dateFormat)
            }
        }
    }
}

@Composable
fun LogCard(log: SmsLog, dateFormat: SimpleDateFormat) {
    val timeStr = remember(log.timestamp) { dateFormat.format(Date(log.timestamp)) }

    val isSystemLog = log.status == SmsLog.Status.ERROR || log.status == SmsLog.Status.SYSTEM

    val (statusText, statusColor) = when (log.status) {
        SmsLog.Status.RECEIVED -> "已接收" to MaterialTheme.colorScheme.primary
        SmsLog.Status.FORWARDED -> "已转发" to Color(0xFF4CAF50)
        SmsLog.Status.FAILED -> "转发失败" to MaterialTheme.colorScheme.error
        SmsLog.Status.ERROR -> "异常" to MaterialTheme.colorScheme.error
        SmsLog.Status.SYSTEM -> "系统" to MaterialTheme.colorScheme.outline
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSystemLog) {
                    Text(
                        text = if (log.status == SmsLog.Status.ERROR) "系统异常" else "系统事件",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (log.status == SmsLog.Status.ERROR) MaterialTheme.colorScheme.error
                               else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = log.sender,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                }
                Surface(
                    color = statusColor.copy(alpha = 0.12f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = if (isSystemLog) (log.errorMessage ?: log.body) else log.body,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (log.errorMessage != null && log.status == SmsLog.Status.FAILED) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = log.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (log.simName.isNotEmpty()) {
                    Text(
                        text = log.simName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
fun SimRuleCard(
    rule: ForwardRule,
    editMode: Boolean,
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
                    },
                    enabled = editMode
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
                singleLine = true,
                enabled = editMode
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
                singleLine = true,
                enabled = editMode
            )

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = { onTest(rule.copy(simPhoneNumber = phoneNumber, webhookUrl = webhookUrl)) },
                enabled = editMode && webhookUrl.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("发送测试消息")
            }
        }
    }
}

private fun detectSimCards(context: android.content.Context): List<Pair<Int, String>> {
    val result = try {
        val subscriptionManager = context.getSystemService(SubscriptionManager::class.java)
        val subs = subscriptionManager?.activeSubscriptionInfoList ?: emptyList()
        subs.map { info ->
            info.simSlotIndex to (info.carrierName?.toString() ?: "SIM ${info.simSlotIndex + 1}")
        }
    } catch (e: SecurityException) {
        emptyList()
    } catch (e: Exception) {
        emptyList()
    }
    // Fallback: if no SIM detected (permission not granted yet or no SIM), show defaults
    return result.ifEmpty { listOf(0 to "SIM 1", 1 to "SIM 2") }
}

/**
 * 导出配置到文件
 */
private fun exportConfiguration(context: android.content.Context, configStore: ConfigStore) {
    try {
        val configJson = configStore.exportConfig()
        val file = File(context.getExternalFilesDir(null), "feisms_config.json")
        file.writeText(configJson)

        // 同时复制到 Download 目录方便用户访问
        val downloadFile = File("/sdcard/Download/feisms_config.json")
        downloadFile.writeText(configJson)

        Toast.makeText(
            context,
            "配置已导出到：Download/feisms_config.json",
            Toast.LENGTH_LONG
        ).show()
    } catch (e: Exception) {
        Toast.makeText(context, "导出失败：${e.message}", Toast.LENGTH_SHORT).show()
    }
}

/**
 * 从文件导入配置
 */
private fun importConfiguration(
    context: android.content.Context,
    configStore: ConfigStore,
    onSuccess: () -> Unit
) {
    try {
        val downloadFile = File("/sdcard/Download/feisms_config.json")
        if (!downloadFile.exists()) {
            Toast.makeText(context, "未找到配置文件：Download/feisms_config.json", Toast.LENGTH_SHORT).show()
            return
        }

        val configJson = downloadFile.readText()
        val success = configStore.importConfig(configJson)

        if (success) {
            onSuccess()
            Toast.makeText(context, "配置导入成功！", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "配置文件格式错误", Toast.LENGTH_SHORT).show()
        }
    } catch (e: Exception) {
        Toast.makeText(context, "导入失败：${e.message}", Toast.LENGTH_SHORT).show()
    }
}
