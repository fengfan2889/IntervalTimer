package com.example.intervaltimer.detail

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.intervaltimer.data.RunMode
import com.example.intervaltimer.data.TimerStatus
import com.example.intervaltimer.service.TimerForegroundService
import com.example.intervaltimer.service.TimerServiceState
import com.example.intervaltimer.theme.IntervalTimerTheme
import com.example.intervaltimer.util.TimeFormat

class TimerDetailActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IntervalTimerTheme {
                DetailScreen()
            }
        }
    }
}

@Composable
fun DetailScreen() {
    val context = LocalContext.current
    val session by TimerServiceState.session.collectAsState()
    val remainingSeconds by TimerServiceState.remainingSeconds.collectAsState()
    var showStopConfirm by rememberSaveable { mutableStateOf(false) }

    val s = session
    if (s == null) {
        // 无运行会话：显示空状态 + 返回
        Scaffold(modifier = Modifier.fillMaxSize()) { inner ->
            Column(
                modifier = Modifier.fillMaxSize().padding(inner).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("当前没有进行中的计时", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(16.dp))
                TextButton(onClick = { context.startActivity(android.content.Intent(context, com.example.intervaltimer.MainActivity::class.java)) }) {
                    Text("返回配置页")
                }
            }
        }
        return
    }

    val segment = s.currentSegment
    val isLast = s.isLastSegment
    val totalSegments = if (s.mode == RunMode.PRESET) s.segments.size else s.currentIndex + 1

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 段名 + 序号
            Text(
                text = segment?.label ?: "—",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (s.mode == RunMode.PRESET) "第 ${s.currentIndex + 1} 段 / 共 $totalSegments 段"
                else "第 ${s.currentIndex + 1} 段",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )

            Spacer(Modifier.height(40.dp))

            // 剩余时间大字
            val display = when (s.status) {
                TimerStatus.SEGMENT_END -> "00:00"
                else -> TimeFormat.formatClock(remainingSeconds)
            }
            Text(
                text = display,
                fontSize = 88.sp,
                fontWeight = FontWeight.Bold,
                color = if (s.status == TimerStatus.SEGMENT_END) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
            )

            Spacer(Modifier.height(24.dp))

            // 进度条
            if (s.mode == RunMode.PRESET && totalSegments > 0) {
                val progress = ((s.currentIndex + 1f) / totalSegments).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                )
            }

            Spacer(Modifier.height(48.dp))

            // 状态提示
            if (s.status == TimerStatus.SEGMENT_END) {
                Text(
                    text = "本段已完成",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else if (s.status == TimerStatus.PAUSED) {
                Text("已暂停", style = MaterialTheme.typography.titleMedium)
            } else if (s.status == TimerStatus.FINISHED) {
                Text("全部完成 🎉", style = MaterialTheme.typography.titleMedium)
            }

            Spacer(Modifier.weight(1f))

            // 主操作区
            when (s.status) {
                TimerStatus.RUNNING -> {
                    PrimaryRow(
                        primaryText = "暂停",
                        primary = {
                            TimerForegroundService.pauseResume(context)
                        },
                    )
                }

                TimerStatus.PAUSED -> {
                    PrimaryRow(
                        primaryText = "继续",
                        primary = {
                            TimerForegroundService.pauseResume(context)
                        },
                    )
                }

                TimerStatus.SEGMENT_END -> {
                    if (s.mode == RunMode.MANUAL) {
                        ManualNextInput()
                    } else {
                        // 预设：确认进入下一段（或完成）
                        val label = if (isLast) "完成" else "进入下一段"
                        PrimaryRow(
                            primaryText = label,
                            primary = {
                                TimerForegroundService.confirmNext(context)
                            },
                        )
                    }
                }

                TimerStatus.FINISHED -> {
                    TextButton(onClick = {
                        context.startActivity(android.content.Intent(context, com.example.intervaltimer.MainActivity::class.java))
                    }) { Text("返回") }
                }

                else -> {}
            }

            Spacer(Modifier.height(12.dp))

            // 停止按钮（红色，二次确认）
            Button(
                onClick = { showStopConfirm = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                ),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Text("停止", style = MaterialTheme.typography.titleMedium)
            }
        }
    }

    if (showStopConfirm) {
        AlertDialog(
            onDismissRequest = { showStopConfirm = false },
            title = { Text("停止整个计时？") },
            text = { Text("当前所有进度将丢失。") },
            confirmButton = {
                TextButton(onClick = {
                    showStopConfirm = false
                    TimerForegroundService.stop(context)
                }) { Text("停止", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showStopConfirm = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun PrimaryRow(primaryText: String, primary: () -> Unit) {
    Button(
        onClick = primary,
        modifier = Modifier.fillMaxWidth().height(64.dp),
    ) {
        Text(primaryText, style = MaterialTheme.typography.titleLarge)
    }
}

/** 逐段手动模式：输入下一段时长 + 确认。 */
@Composable
private fun ManualNextInput() {
    val context = LocalContext.current
    var minutes by rememberSaveable { mutableStateOf("") }
    var seconds by rememberSaveable { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text("设置下一段时长", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = minutes,
                onValueChange = { minutes = it.filter(Char::isDigit).take(3) },
                label = { Text("分") },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(
                value = seconds,
                onValueChange = { seconds = it.filter(Char::isDigit).take(2) },
                label = { Text("秒") },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                val m = minutes.toLongOrNull() ?: 0L
                val s = seconds.toLongOrNull() ?: 0L
                val total = m * 60 + s
                if (total > 0) {
                    TimerForegroundService.setNextDuration(context, total)
                }
            },
            modifier = Modifier.fillMaxWidth().height(64.dp),
        ) {
            Text("开始下一段", style = MaterialTheme.typography.titleLarge)
        }
    }
}
