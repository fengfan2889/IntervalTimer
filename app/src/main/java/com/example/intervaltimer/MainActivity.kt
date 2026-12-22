package com.example.intervaltimer

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.activity.viewModels
import com.example.intervaltimer.data.RunMode
import com.example.intervaltimer.data.TimerSegment
import com.example.intervaltimer.reminder.RestReminderForegroundService
import com.example.intervaltimer.reminder.RestReminderIntensity
import com.example.intervaltimer.reminder.RestReminderLog
import com.example.intervaltimer.reminder.RestReminderLogEvent
import com.example.intervaltimer.reminder.RestReminderLogPolicy
import com.example.intervaltimer.reminder.RestReminderLogStore
import com.example.intervaltimer.reminder.RestReminderLogic
import com.example.intervaltimer.reminder.RestReminderNotifier
import com.example.intervaltimer.reminder.RestReminderScheduler
import com.example.intervaltimer.reminder.RestReminderSettings
import com.example.intervaltimer.reminder.RestReminderStore
import com.example.intervaltimer.service.TimerForegroundService
import com.example.intervaltimer.theme.IntervalTimerTheme
import com.example.intervaltimer.util.AutoStartGuide
import com.example.intervaltimer.util.TimeFormat
import com.example.intervaltimer.viewmodel.ConfigUiState
import com.example.intervaltimer.viewmodel.TimerConfigViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: TimerConfigViewModel by viewModels {
        TimerConfigViewModel.Companion.Factory(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IntervalTimerTheme {
                ConfigScreen(viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigScreen(viewModel: TimerConfigViewModel) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val restStore = remember { RestReminderStore(context) }
    val restSettings by restStore.settings.collectAsState(initial = RestReminderSettings())
    val restLogStore = remember { RestReminderLogStore(context) }
    val logs by restLogStore.logs.collectAsState(initial = emptyList())
    var showHistory by remember { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var exactAlarmGranted by remember { mutableStateOf(canScheduleExactAlarms(context)) }
    val exactAlarmLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        exactAlarmGranted = canScheduleExactAlarms(context)
    }
    // 悬浮窗（显示在其他应用上层）权限：亮屏使用其他 App 时弹出全屏提醒页所必需
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    val overlayLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        overlayGranted = Settings.canDrawOverlays(context)
    }
    // Android 13+ 通知权限运行时请求
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* 授权结果；后续在启动时提示 */ }
    var askPermission by rememberSaveable { mutableStateOf(false) }
    // 省电策略豁免请求
    val batteryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { /* 用户在系统页面上操作，无需处理结果 */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askPermission = true
        }
    }
    LaunchedEffect(askPermission) {
        if (askPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            askPermission = false
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Text(
                    text = if (selectedTab == 0) "分段计时器" else "晚间休息提醒",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_tab_timer),
                            contentDescription = null,
                        )
                    },
                    label = { Text("分段计时") },
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        exactAlarmGranted = canScheduleExactAlarms(context)
                        overlayGranted = Settings.canDrawOverlays(context)
                    },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_tab_reminder),
                            contentDescription = null,
                        )
                    },
                    label = { Text("休息提醒") },
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
        ) {
            if (selectedTab == 0) {
                ModeSwitcher(state = state, viewModel = viewModel)
                Spacer(Modifier.height(8.dp))
                if (!state.loading) {
                    SegmentList(state = state, viewModel = viewModel)
                }
                Spacer(Modifier.weight(1f))
                val totalText = TimeFormat.formatDuration(state.totalSeconds)
                Text(
                    text = if (state.mode == RunMode.PRESET) "总时长：$totalText · 共 ${state.segments.size} 段"
                    else "起始段时长：$totalText",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        viewModel.persist()
                        val s = state
                        if (s.segments.isNotEmpty()) {
                            TimerForegroundService.start(
                                context,
                                sessionId = System.currentTimeMillis(),
                                mode = s.mode,
                                segments = s.segments.map {
                                    TimerSegment(it.id, it.label, it.durationSeconds)
                                },
                            )
                            context.startActivity(
                                Intent(context, com.example.intervaltimer.detail.TimerDetailActivity::class.java)
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    enabled = state.segments.isNotEmpty(),
                ) {
                    Text("开始计时", style = MaterialTheme.typography.titleMedium)
                }

                Spacer(Modifier.height(12.dp))
                BackendGuardCard(context = context, batteryLauncher = batteryLauncher)
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RestReminderCard(
                            settings = restSettings,
                            onEnabledChange = { enabled ->
                                scope.launch {
                                    restStore.setEnabled(enabled)
                                    val updated = restSettings.copy(enabled = enabled)
                                    if (enabled) {
                                        RestReminderScheduler.scheduleNext(context, updated)
                                        RestReminderForegroundService.refresh(context, updated)
                                    } else {
                                        restStore.clearSilence()
                                        RestReminderScheduler.cancel(context)
                                        RestReminderForegroundService.stop(context)
                                        RestReminderNotifier.cancel(context)
                                    }
                                }
                            },
                            onStartChange = { minutes ->
                                scope.launch {
                                    restStore.setStartMinutes(minutes)
                                    val updated = restSettings.copy(startMinutesOfDay = minutes)
                                    RestReminderScheduler.scheduleNext(context, updated)
                                    RestReminderForegroundService.refresh(context, updated)
                                }
                            },
                            onEndChange = { minutes ->
                                scope.launch {
                                    restStore.setEndMinutes(minutes)
                                    val updated = restSettings.copy(endMinutesOfDay = minutes)
                                    RestReminderScheduler.scheduleNext(context, updated)
                                    RestReminderForegroundService.refresh(context, updated)
                                }
                            },
                            onIntervalChange = { minutes ->
                                scope.launch {
                                    restStore.setIntervalMinutes(minutes)
                                    val updated = restSettings.copy(intervalMinutes = minutes)
                                    RestReminderScheduler.scheduleNext(context, updated)
                                    RestReminderForegroundService.refresh(context, updated)
                                }
                            },
                            onIntensityChange = { intensity ->
                                scope.launch { restStore.setIntensity(intensity) }
                            },
                            onHighReliabilityChange = { enabled ->
                                scope.launch {
                                    restStore.setHighReliabilityEnabled(enabled)
                                    val updated = restSettings.copy(highReliabilityEnabled = enabled)
                                    RestReminderForegroundService.refresh(context, updated)
                                }
                            },
                        )
                    FilledTonalButton(
                        onClick = { showHistory = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("查看提醒历史")
                    }
                    ExactAlarmPermissionCard(
                        granted = exactAlarmGranted,
                        onOpenSettings = {
                            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                    .setData(Uri.parse("package:${context.packageName}"))
                            } else {
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                    .setData(Uri.parse("package:${context.packageName}"))
                            }
                            try {
                                exactAlarmLauncher.launch(intent)
                            } catch (e: Exception) {
                                exactAlarmLauncher.launch(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                        .setData(Uri.parse("package:${context.packageName}"))
                                )
                            }
                        },
                    )
                    OverlayPermissionCard(
                        granted = overlayGranted,
                        onOpenSettings = {
                            overlayLauncher.launch(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}"),
                                )
                            )
                        },
                    )
                }
            }
        }
    }

    if (showHistory) {
        RestReminderHistorySheet(
            logs = logs,
            onDismiss = { showHistory = false },
            onClear = {
                scope.launch { restLogStore.clear() }
            },
        )
    }
}

private fun canScheduleExactAlarms(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
    } else {
        true
    }

@Composable
private fun ExactAlarmPermissionCard(
    granted: Boolean,
    onOpenSettings: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "精确闹钟权限",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (granted) "已允许精确闹钟，休息提醒可按固定节拍准时触发。"
                else "未允许时，休息提醒的 5 分钟节拍可能被系统延后。请在系统设置中开启「闹钟与提醒 / 精确闹钟」。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (!granted) {
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                    Text("去开启精确闹钟权限")
                }
            }
        }
    }
}

@Composable
private fun OverlayPermissionCard(
    granted: Boolean,
    onOpenSettings: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "悬浮窗权限（显示在其他应用上层）",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (granted) "已允许，亮屏使用其他 App 时也能自动弹出全屏提醒页。"
                else "未允许时，正在使用其他 App 时系统会拦截全屏页，只显示通知横幅。请在系统设置中允许「显示在其他应用上层」。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (!granted) {
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                    Text("去开启悬浮窗权限")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RestReminderCard(
    settings: RestReminderSettings,
    onEnabledChange: (Boolean) -> Unit,
    onStartChange: (Int) -> Unit,
    onEndChange: (Int) -> Unit,
    onIntervalChange: (Int) -> Unit,
    onIntensityChange: (RestReminderIntensity) -> Unit,
    onHighReliabilityChange: (Boolean) -> Unit,
) {
    var showStartPicker by rememberSaveable { mutableStateOf(false) }
    var showEndPicker by rememberSaveable { mutableStateOf(false) }
    val intervalOptions = listOf(1, 3, 5, 10, 15, 30, 60)

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("晚间休息提醒", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "在设定时间窗口内，屏幕亮时按固定节拍提醒休息",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = settings.enabled, onCheckedChange = onEnabledChange)
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButtonLike(
                    label = "开始 ${RestReminderLogic.formatMinutesOfDay(settings.startMinutesOfDay)}",
                    modifier = Modifier.weight(1f),
                    onClick = { showStartPicker = true },
                )
                OutlinedButtonLike(
                    label = "结束 ${RestReminderLogic.formatMinutesOfDay(settings.endMinutesOfDay)}",
                    modifier = Modifier.weight(1f),
                    onClick = { showEndPicker = true },
                )
            }
            Text(
                "默认 23:00-06:00（支持跨日）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )

            Spacer(Modifier.height(8.dp))
            SettingSelectRow(
                title = "提醒间隔",
                value = "每 ${settings.intervalMinutes} 分钟",
                options = intervalOptions.map { it to "${it} 分钟" },
                onSelect = { onIntervalChange(it) },
            )

            Spacer(Modifier.height(8.dp))
            SettingSelectRow(
                title = "提醒强度",
                value = intensityLabel(settings.intensity),
                options = RestReminderIntensity.entries.map { it to intensityLabel(it) },
                onSelect = { onIntensityChange(it) },
            )

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("高可靠常驻模式", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "开启后显示常驻通知，提醒更稳定但更耗电",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = settings.highReliabilityEnabled,
                    onCheckedChange = onHighReliabilityChange,
                    enabled = settings.enabled,
                )
            }
        }
    }

    if (showStartPicker) {
        MinutesOfDayPickerDialog(
            title = "开始时间",
            initialMinutes = settings.startMinutesOfDay,
            onConfirm = { onStartChange(it); showStartPicker = false },
            onDismiss = { showStartPicker = false },
        )
    }
    if (showEndPicker) {
        MinutesOfDayPickerDialog(
            title = "结束时间",
            initialMinutes = settings.endMinutesOfDay,
            onConfirm = { onEndChange(it); showEndPicker = false },
            onDismiss = { showEndPicker = false },
        )
    }
}

@Composable
private fun OutlinedButtonLike(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = modifier) { Text(label) }
}

@Composable
private fun <T> SettingSelectRow(
    title: String,
    value: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
) {
    var show by remember { mutableStateOf(false) }
    FilledTonalButton(onClick = { show = true }, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, modifier = Modifier.weight(1f))
            Text(value, color = MaterialTheme.colorScheme.primary)
        }
    }
    if (show) {
        AlertDialog(
            onDismissRequest = { show = false },
            title = { Text(title) },
            text = {
                LazyColumn {
                    itemsIndexed(options) { _, item ->
                        TextButton(
                            onClick = { onSelect(item.first); show = false },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(item.second, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { show = false }) { Text("取消") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MinutesOfDayPickerDialog(
    title: String,
    initialMinutes: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = (initialMinutes / 60).coerceIn(0, 23),
        initialMinute = (initialMinutes % 60).coerceIn(0, 59),
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private fun intensityLabel(intensity: RestReminderIntensity): String = when (intensity) {
    RestReminderIntensity.NOTIFICATION_ONLY -> "仅通知"
    RestReminderIntensity.VIBRATE -> "通知 + 震动"
    RestReminderIntensity.SOUND -> "通知 + 声音"
    RestReminderIntensity.SOUND_VIBRATE -> "通知 + 声音 + 震动"
    RestReminderIntensity.FULL_SCREEN_STRONG -> "全屏强提醒（声音+震动+全屏）"
}

/** 提醒历史弹窗：逐条展示，空态提示，底部清空（二次确认）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RestReminderHistorySheet(
    logs: List<RestReminderLog>,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
) {
    var confirmClear by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()
    val timeFormat = remember { java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()) }
    val groups = remember(logs) { RestReminderLogPolicy.groupByMinute(logs) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text("提醒历史（${groups.size} 条）", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            if (groups.isEmpty()) {
                Text(
                    "暂无提醒记录",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp).fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    itemsIndexed(groups) { _, group ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(timeFormat.format(java.util.Date(group.minuteStart)), style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    group.intensity?.let { intensityLabel(it) } ?: "—",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                group.events.joinToString(" → ") { eventLabel(it) },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(
                onClick = { confirmClear = true },
                modifier = Modifier.fillMaxWidth(),
                enabled = logs.isNotEmpty(),
            ) {
                Text("清空历史")
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空提醒历史") },
            text = { Text("确定删除全部 ${logs.size} 条记录？此操作不可撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    onClear()
                    confirmClear = false
                }) { Text("清空") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } },
        )
    }
}

private fun eventLabel(event: RestReminderLogEvent): String = when (event) {
    RestReminderLogEvent.REMINDER_SHOWN -> "已提醒"
    RestReminderLogEvent.ACK -> "我已休息"
    RestReminderLogEvent.SNOOZE -> "暂停今晚"
    RestReminderLogEvent.DISABLE -> "关闭功能"
    RestReminderLogEvent.DISMISS -> "稍后"
}

/** 后台运行保障：自启动引导 + 省电策略豁免。 */
@Composable
private fun BackendGuardCard(
    context: Context,
    batteryLauncher: androidx.activity.result.ActivityResultLauncher<Intent>,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "后台运行保障",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "部分系统（尤其国产 ROM）会拦截后台倒计时。建议允许自启动并将本应用设为不受省电限制。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = { AutoStartGuide.open(context) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("自启动设置")
                }
                FilledTonalButton(
                    onClick = {
                        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                        if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
                            try {
                                batteryLauncher.launch(
                                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                        .setData(Uri.parse("package:${context.packageName}"))
                                )
                            } catch (e: Exception) {
                                // 部分设备不支持该入口，兜底打开电池优化设置列表
                                batteryLauncher.launch(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("省电豁免")
                }
            }
        }
    }
}

@Composable
private fun ModeSwitcher(state: ConfigUiState, viewModel: TimerConfigViewModel) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = state.mode == RunMode.PRESET,
            onClick = { viewModel.setMode(RunMode.PRESET) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
        ) {
            Text("预设序列")
        }
        SegmentedButton(
            selected = state.mode == RunMode.MANUAL,
            onClick = { viewModel.setMode(RunMode.MANUAL) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
        ) {
            Text("逐段手动")
        }
    }
    Text(
        text = when (state.mode) {
            RunMode.PRESET -> "按序运行预设的多段时间"
            RunMode.MANUAL -> "每段结束后手动设定下一段时长"
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, start = 4.dp),
    )
}

@Composable
private fun ColumnScope.SegmentList(state: ConfigUiState, viewModel: TimerConfigViewModel) {
    LazyColumn(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(state.segments) { index, segment ->
            SegmentCard(
                index = index,
                segment = segment,
                mode = state.mode,
                onLabel = { viewModel.updateLabel(index, it) },
                onEditDuration = { viewModel.updateDuration(index, it) },
                onDelete = { viewModel.removeSegment(index) },
                canDelete = state.segments.size > 1,
            )
        }
        item {
            FilledTonalButton(
                onClick = { viewModel.addSegment() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (state.mode == RunMode.MANUAL) "添加/继续下一段" else "添加段")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SegmentCard(
    index: Int,
    segment: com.example.intervaltimer.viewmodel.EditableSegment,
    mode: RunMode,
    onLabel: (String) -> Unit,
    onEditDuration: (Long) -> Unit,
    onDelete: () -> Unit,
    canDelete: Boolean,
) {
    var showDurationEditor by rememberSaveable { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${index + 1}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(end = 12.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                OutlinedTextField(
                    value = segment.label,
                    onValueChange = onLabel,
                    singleLine = true,
                    label = { Text("段名") },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = { showDurationEditor = true }) {
                    Text(TimeFormat.formatDuration(segment.durationSeconds))
                }
            }
            if (canDelete) {
                IconButton(onClick = onDelete) {
                    Icon(
                        painter = painterResource(android.R.drawable.ic_menu_close_clear_cancel),
                        contentDescription = "删除",
                    )
                }
            }
        }
    }

    if (showDurationEditor) {
        DurationEditorSheet(
            initialSeconds = segment.durationSeconds,
            onConfirm = { onEditDuration(it); showDurationEditor = false },
            onDismiss = { showDurationEditor = false },
        )
    }
}

/** 时长编辑底部弹窗：分/秒输入。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DurationEditorSheet(
    initialSeconds: Long,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    var minutes by rememberSaveable { mutableStateOf((initialSeconds / 60).toString()) }
    var seconds by rememberSaveable { mutableStateOf((initialSeconds % 60).toString()) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("设置时长", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = minutes,
                    onValueChange = { minutes = it.filter(Char::isDigit).take(3) },
                    label = { Text("分") },
                    modifier = Modifier.weight(1f),
                )
                Text(" : ", modifier = Modifier.padding(horizontal = 8.dp))
                OutlinedTextField(
                    value = seconds,
                    onValueChange = { seconds = it.filter(Char::isDigit).take(2) },
                    label = { Text("秒") },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    val m = minutes.toLongOrNull() ?: 0L
                    val s = seconds.toLongOrNull() ?: 0L
                    val total = m * 60 + s
                    if (total > 0) onConfirm(total)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("确定")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
