package com.example.intervaltimer.segment

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.intervaltimer.data.RunMode
import com.example.intervaltimer.detail.TimerDetailActivity
import com.example.intervaltimer.service.TimerForegroundService
import com.example.intervaltimer.service.TimerServiceState
import com.example.intervaltimer.theme.IntervalTimerTheme

/** 结束当前 Activity。 */
private fun close(context: android.content.Context) {
    (context as? android.app.Activity)?.finish()
}

/**
 * 段结束全屏确认页（showWhenLocked，可锁屏显示）。
 * - 预设模式：确认 → 下一段 / 终止
 * - 逐段手动：设置下一段 / 终止（跳转详情页输入时长）
 */
class SegmentEndActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IntervalTimerTheme {
                SegmentEndScreen()
            }
        }
    }
}

@Composable
fun SegmentEndScreen() {
    val context = LocalContext.current
    val session by TimerServiceState.session.collectAsState()

    val s = session
    val segment = s?.currentSegment
    val isLast = s?.isLastSegment ?: false
    val isManual = s?.mode == RunMode.MANUAL

    Scaffold(modifier = Modifier.fillMaxSize()) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "⏰",
                fontSize = 64.sp,
            )
            Spacer(Modifier.height(16.dp))

            Text(
                text = "“${segment?.label ?: "本段"}”已完成",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))

            if (isManual) {
                Text(
                    text = "请设置下一段时长",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (isLast) {
                Text(
                    text = "这是最后一段，全部完成",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = "点击确认进入下一段",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(48.dp))

            // 主确认按钮
            if (isManual) {
                Button(
                    onClick = {
                        val i = Intent(context, TimerDetailActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        context.startActivity(i)
                        close(context)
                    },
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                ) {
                    Text("设置下一段并继续", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = {
                        TimerForegroundService.confirmNext(context)
                        close(context)
                    },
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                ) {
                    Text(
                        text = if (isLast) "完成" else "进入下一段",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            TextButton(onClick = {
                TimerForegroundService.stop(context)
                close(context)
            }) {
                Text("终止整个计时", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
