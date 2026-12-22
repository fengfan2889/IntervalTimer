# IntervalTimer（分段计时器）

一个 Android 原生工具 App，包含两条相互独立的业务线：

1. **分段倒计时**：配置多段时长不一的连续倒计时序列（预设序列 / 逐段手动），支持后台/锁屏运行，段到点全屏确认后进入下一段。
2. **晚间休息提醒**：在自定义时间窗口内按固定节拍提醒休息，支持 5 档强度（含全屏强提醒）、可选高可靠常驻模式，并记录提醒历史。

## 功能特性

### 分段计时
- 两种模式：**预设时长序列**（如 25/5/25/10 分钟）与**逐段手动**（每段结束手动设定下一段）
- 基于单调时钟校对剩余时间（非 sleep 累加），后台/锁屏不漂移
- 前台服务（`specialUse`，无 3 分钟超时）+ 精确闹钟 + 通知动作
- 详情页：当前段/剩余时间大字、总进度条、暂停·继续·停止（二次确认）、逐段模式输入下一段
- 段结束全屏确认页（可锁屏显示）；被杀/开机后恢复运行会话
- 后台运行保障：国产 ROM 自启动引导 + 省电策略豁免

### 晚间休息提醒
- 可开关（默认关闭），自定义生效窗口（默认 23:00–次日 06:00，支持跨日）
- 固定节拍（默认 5 分钟，1–60 可配）；仅在窗口内、未静默且屏幕亮时提醒，屏幕灭跳过不补发
- 5 档强度：仅通知 / +震动 / +声音 / +声音震动 / 全屏强提醒
- 动作：通知栏「我已休息 / 暂停今晚 / 关闭功能」；全屏页仅保留「稍后」
- 可选高可靠常驻模式（`specialUse` 前台服务 + 常驻通知）
- **提醒历史**：记录 `REMINDER_SHOWN / ACK / SNOOZE / DISABLE / DISMISS`，独立 DataStore 存最近 200 条，历史弹窗按分钟合并展示，支持清空（二次确认）
- 权限引导卡片：精确闹钟权限、悬浮窗权限（亮屏使用其他 App 时弹出全屏页所需）

## 技术栈

| 类别 | 选型 |
|---|---|
| 语言 / UI | Kotlin 2.1.20 + Jetpack Compose（Material 3） |
| 架构组件 | ViewModel + StateFlow + `lifecycle-runtime-compose` |
| 持久化 | DataStore Preferences（`timer_prefs` / `rest_reminder_prefs` / `rest_reminder_logs` 三套独立文件） |
| 后台 | 前台服务 `specialUse` + `AlarmManager` 精确闹钟 + `BroadcastReceiver` |
| 提示 | `RingtoneManager` / `Vibrator` / 通知渠道 / `fullScreenIntent` |
| 工程 | Gradle 8.14.3 + AGP 8.13.2，`libs.versions.toml` 版本目录 |
| 构建配置 | minSdk 26 / targetSdk 34 / compileSdk 36，JDK 17 |
| 测试 | JUnit 4（4 个 JVM 单测文件，41 用例） |

## 项目结构

```
app/src/main/java/com/example/intervaltimer/
├── MainActivity.kt                 # 入口：底部导航两 Tab、配置页、权限引导、历史弹窗
├── viewmodel/TimerConfigViewModel.kt
├── data/
│   ├── TimerModels.kt              # 分段模型与会话状态机
│   └── TimerRepository.kt          # timer_prefs 持久化
├── service/
│   ├── TimerForegroundService.kt   # 分段计时内核（状态机/倒计时/段衔接/通知/恢复）
│   └── TimerServiceState.kt        # 进程内单例 StateFlow
├── detail/TimerDetailActivity.kt   # 计时详情页
├── segment/SegmentEndActivity.kt   # 段结束全屏确认页
├── reminder/
│   ├── RestReminderModels.kt       # 设置模型 + 5 档强度
│   ├── RestReminderStore.kt        # rest_reminder_prefs
│   ├── RestReminderLogic.kt        # 窗口/节拍纯函数
│   ├── RestReminderScheduler.kt    # AlarmManager 调度
│   ├── RestReminderReceiver.kt     # 节拍触发与动作处理（埋点入口）
│   ├── RestReminderNotifier.kt     # 分档通知/全屏强提醒
│   ├── RestReminderActivity.kt     # 全屏强提醒页（仅「稍后」）
│   ├── RestReminderForegroundService.kt
│   └── RestReminderLog.kt          # 提醒日志模型/Store/裁剪与合并纯函数
├── receiver/BootReceiver.kt        # 开机恢复
├── audio/TonePlayer.kt             # 提示音/震动
├── theme/                          # 主题
└── util/                           # 常量 / 时间格式 / 自启动引导

app/src/test/java/com/example/intervaltimer/
├── TimeFormatTest.kt               # 12 用例
├── TimerSessionTest.kt             # 13 用例
└── reminder/
    ├── RestReminderLogicTest.kt    # 7 用例
    └── RestReminderLogTest.kt      # 9 用例（裁剪 6 + 合并 3）
```

## 构建与运行

前置：Android SDK（`local.properties` 中配置 `sdk.dir`）、JDK 17。

```bash
# 编译 Debug APK
./gradlew assembleDebug

# 运行 JVM 单元测试
./gradlew testDebugUnitTest

# 安装到已连接设备
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

## 权限说明

| 权限 | 用途 |
|---|---|
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | 计时与高可靠提醒的前台服务 |
| `POST_NOTIFICATIONS` | Android 13+ 通知 |
| `USE_FULL_SCREEN_INTENT` | 锁屏/灭屏全屏提示 |
| `SYSTEM_ALERT_WINDOW` | 亮屏使用其他 App 时弹出全屏提醒页（后台启动 Activity 豁免） |
| `SCHEDULE_EXACT_ALARM` | 休息提醒固定节拍准时触发 |
| `RECEIVE_BOOT_COMPLETED` | 开机恢复计时/提醒调度 |
| `VIBRATE` | 提醒震动 |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | 省电策略豁免引导 |

> 国产 ROM 若仍拦截全屏页，可能需在系统设置额外开启「后台弹出界面」权限。

## 测试

| 文件 | 用例数 | 覆盖 |
|---|---|---|
| `TimeFormatTest` | 12 | 时间/时长格式化 |
| `TimerSessionTest` | 13 | 剩余时间计算、边界、暂停恢复 |
| `RestReminderLogicTest` | 7 | 跨日窗口、固定节拍、窗口结束时刻 |
| `RestReminderLogTest` | 9 | 日志裁剪（上限/排序/幂等）、按分钟合并 |
| **合计** | **41** | 全部通过 |

## 文档

- [设计文档](doc/设计文档.md)：架构、数据模型、核心流程、各 Phase 设计与决策
- [开发计划](doc/开发计划.md)：Phase 1–9 任务清单与完成状态
- [开发日志](doc/开发日志.md)：按时间记录每次变更与验证结果
- [需求讨论-休息提醒与后台常驻](doc/需求讨论-休息提醒与后台常驻.md)：休息提醒方案选型记录
- [AGENTS.md](AGENTS.md)：项目开发规则（设计先行、文档维护要求）
