# FeiSMS - 短信转发到飞书

Android 应用，手机收到短信后自动转发到飞书群。支持多 SIM 卡，不同 SIM 卡可转发到不同飞书群。

## 功能

- 短信实时转发到飞书（卡片消息，蓝色）
- 多 SIM 卡支持，按 SIM 卡分别配置
- 低电量告警（<20% 未充电时发送红色卡片通知）
- 开机自启动，后台常驻运行
- 发送测试消息验证配置
- 配置自动备份和手动导出/导入（避免重装应用后重新配置）
- 转发的短信自动标记为已读

## 安装

### 环境要求

- Android Studio
- JDK 17
- Android SDK (compileSdk 35, minSdk 26)

### 构建

```bash
# 命令行构建
export JAVA_HOME=/opt/homebrew/opt/openjdk@17  # macOS Homebrew
./gradlew :app:assembleDebug

# APK 输出路径
app/build/outputs/apk/debug/app-debug.apk
```

或用 Android Studio 打开项目直接运行。

### 安装到手机

1. 手机开启 **开发者模式** 和 **USB 调试**
2. USB 连接电脑
3. Android Studio 点击 Run，或命令行：
```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

## 飞书配置

### 1. 创建群

打开飞书，创建一个群（如"短信通知"），或使用已有群。

### 2. 添加自定义机器人

1. 进入群聊 → 右上角 **群设置**（⚙️）
2. **群机器人** → **添加机器人**
3. 选择 **自定义机器人**
4. 填写名称（如"短信转发"）→ **添加**

### 3. 复制 Webhook URL

添加成功后会显示 Webhook 地址：

```
https://open.feishu.cn/open-apis/bot/v2/hook/xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx
```

复制此 URL，后续填入 FeiSMS 应用。

### 4. 多 SIM 卡配置示例

| SIM 卡 | 飞书群 | 用途 |
|--------|--------|------|
| SIM 1 - 中国移动 | "工作短信"群的机器人 Webhook | 工作号短信转发 |
| SIM 2 - 中国联通 | "个人短信"群的机器人 Webhook | 个人号短信转发 |
| 低电量告警 | 任一群的机器人 Webhook | 电量低于 20% 告警 |

不同 SIM 卡可以使用相同或不同的 Webhook URL。

## 应用配置

1. 打开 FeiSMS 应用
2. 首次打开会请求权限（短信、电话状态、通知），全部允许
3. 在对应 SIM 卡区域填写：
   - **手机号**：该 SIM 卡的手机号
   - **Webhook URL**：飞书自定义机器人的 Webhook 地址
4. 打开 SIM 卡的 **启用开关**
5. 点击 **发送测试消息** 验证配置是否成功
6. 打开顶部 **总开关** 启动转发服务

### 低电量告警配置

1. 在低电量告警区域填写 Webhook URL
2. 打开启用开关
3. 当手机未充电且电量低于 20% 时，会自动发送一条红色告警卡片

## 配置管理

### 自动备份（推荐）

应用会自动备份所有配置到系统备份中，当你在**同一台设备**上重新安装时，配置会自动恢复，无需手动操作。

**包含的配置**：
- 总开关状态
- 所有 SIM 卡的配置（手机号、Webhook URL、启用状态）
- 低电量告警配置

**恢复条件**：
- 同一台设备
- 使用相同的 Google 账号（Android Auto Backup）
- 未清除设备数据

### 手动导出/导入

适用于换新手机或跨设备同步配置的场景。

#### 导出配置

1. 点击右上角 **⋮** 菜单
2. 选择 **导出配置**
3. 配置文件会保存到 `/sdcard/Download/feisms_config.json`
4. 可以通过文件管理器复制到其他设备

#### 导入配置

1. 将 `feisms_config.json` 文件复制到目标设备的 `/sdcard/Download/` 目录
2. 打开 FeiSMS 应用
3. 点击右上角 **⋮** 菜单
4. 选择 **导入配置**
5. 配置会立即生效，界面自动更新

**使用场景**：
- 换新手机：在旧手机导出，在新手机导入
- 多台设备同步：一次配置，多设备共享
- 备份保险：定期导出作为额外备份

**注意**：导入配置会覆盖当前所有设置，请谨慎操作。

## 消息样式

### 短信通知（蓝色卡片）

```
┌──────────────────────────────┐
│  📱 新短信通知          🔵   │
├──────────────────────────────┤
│  SIM卡：        接收号码：    │
│  中国移动(卡1)  138xxxx1234  │
│                              │
│  发送者：        时间：       │
│  10086          03-05 10:30  │
├──────────────────────────────┤
│  您的验证码是123456，5分钟    │
│  内有效。                     │
└──────────────────────────────┘
```

### 低电量告警（红色卡片）

```
┌──────────────────────────────┐
│  🔋 低电量警告          🔴   │
├──────────────────────────────┤
│  电量：          时间：       │
│  18%            03-05 10:30  │
├──────────────────────────────┤
│  手机未接电源，电量低于20%，  │
│  请及时充电。                 │
└──────────────────────────────┘
```

## 注意事项

- **权限**：应用需要短信、电话状态、通知等权限才能正常工作
- **后台运行**：国产手机（小米、华为、OPPO 等）可能需要手动将 FeiSMS 加入 **自启动白名单** 和 **电池优化白名单**，否则系统可能杀掉后台服务
- **Webhook 安全**：Webhook URL 相当于密钥，拥有此 URL 的人可以往群里发消息，请勿泄露
- **频率限制**：飞书建议自定义机器人每分钟不超过 100 条消息，正常短信转发不会达到此上限

## 故障排查

### MIUI/小米手机特殊配置（重要！）

MIUI 系统对后台应用有严格的管理策略，需要额外配置才能确保应用稳定运行：

#### 1. 必须使用 Release 版本

**问题现象**：应用无法获得短信权限，或权限被自动撤销

**原因**：MIUI 不允许 DEBUG 版本的应用获得短信等敏感权限。即使通过 adb 授予，系统也会自动撤销。

**解决方案**：
```bash
# 构建 Release 版本（已配置 debug 签名）
./gradlew assembleRelease

# 安装 Release APK
adb install app/build/outputs/apk/release/app-release.apk
```

**技术细节**：
- Debug 版本带有 `DEBUGGABLE` 标志，MIUI 基于安全考虑会限制其敏感权限
- Release 构建会移除此标志，使应用能够正常获得权限
- 项目已配置使用 debug keystore 签名 release 版本，无需额外的签名配置

#### 2. 多层权限配置

**问题现象**：权限显示已授予，但短信仍无法接收

**原因**：Android 权限系统包含三层验证：
1. **Manifest 权限**（用户可见的权限开关）
2. **AppOps 操作权限**（系统级权限控制）
3. **MIUI 系统级限制**（额外的安全策略）

**解决方案**：

```bash
# 检查权限状态
adb shell dumpsys package com.feisms.app | grep -A 5 "runtime permissions"

# 授予 Manifest 权限
adb shell pm grant com.feisms.app android.permission.RECEIVE_SMS
adb shell pm grant com.feisms.app android.permission.READ_SMS

# 设置 AppOps 权限
adb shell appops set com.feisms.app READ_SMS allow
adb shell appops set com.feisms.app RECEIVE_SMS allow
```

**手动配置**（更可靠）：
1. 设置 → 应用 → FeiSMS → 权限管理
2. 将**短信**和**电话**权限设为**"允许"**
3. 必须在 MIUI 界面中手动确认，adb 授予的权限容易被自动撤销

#### 3. 后台运行限制

**问题现象**：应用运行一段时间后停止接收短信

**原因**：MIUI 的 Greezer（冻结器）机制会主动拦截后台应用的广播接收，比 Android 标准的 Doze 模式更激进。

**必做配置**（缺一不可）：

1. **锁定应用**（最重要！）
   - 多任务界面（方形键）→ 找到 FeiSMS → 下拉锁定 🔒
   - 防止系统清理后台应用

2. **省电策略**
   - 设置 → 应用 → FeiSMS → 省电策略 → **无限制**

3. **自启动**
   - 设置 → 应用 → FeiSMS → 自启动 → **开启**

4. **后台弹窗**
   - 设置 → 应用 → FeiSMS → 后台弹窗 → **允许**

5. **电池优化**
   - 设置 → 电池 → 应用电池管理 → FeiSMS → **无限制**

#### 4. 广播接收验证

**检查应用是否能接收短信广播**：

```bash
# 清空日志
adb logcat -c

# 发送测试短信，然后立即查看日志
adb logcat -d | grep -E "SMS_RECEIVED|feisms|Greezer"
```

**正常日志**：应该看到应用接收到 `SMS_RECEIVED` 广播

**问题日志**：如果看到 `Greezer Denial`，说明被 MIUI 拦截，需要完成上述"后台运行限制"的所有配置

### 其他 Android 设备

**华为/荣耀（EMUI/HarmonyOS）**：
- 设置 → 应用 → 应用启动管理 → FeiSMS → 手动管理 → 全部允许

**OPPO/一加（ColorOS）**：
- 设置 → 应用管理 → FeiSMS → 应用权限 → 自启动 → 允许
- 设置 → 电池 → 高耗电应用 → FeiSMS → 允许后台运行

**vivo（OriginOS）**：
- i管家 → 应用管理 → 自启动管理 → FeiSMS → 允许

### 技术原理

**Debug vs Release 的关键差异**：
- Release 构建移除了 `DEBUGGABLE` 标志，使应用能够获得短信等敏感权限
- MIUI 对 debug 应用的限制是系统级的，无法通过 adb 或其他方式绕过

**多层权限验证的复杂性**：
- Manifest 权限：用户可见的权限开关
- AppOps 操作权限：系统级的细粒度控制（`READ_SMS` vs `RECEIVE_SMS`）
- MIUI 系统级限制：Greezer、省电策略等额外的安全机制

**MIUI 后台管理的挑战**：
- 需要同时满足：权限授予 + 自启动 + 省电白名单 + 后台锁定 + Greezer 豁免
- 这五个维度缺一不可，是国产 Android 系统最严格的后台管理机制

## 技术栈

- Kotlin + Android SDK (minSdk 26)
- Jetpack Compose + Material 3
- OkHttp + Gson
- Foreground Service + BroadcastReceiver
