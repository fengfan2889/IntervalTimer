package com.example.intervaltimer.reminder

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.intervaltimer.theme.IntervalTimerTheme
import com.example.intervaltimer.util.TimerConstants

/**
 * 休息提醒全屏强提醒页（可锁屏显示）。
 * Phase 9 起仅保留"稍后"一个按钮：关闭页面 + 记 DISMISS 日志，不改变提醒计划。
 */
class RestReminderActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IntervalTimerTheme {
                RestReminderScreen(onDismiss = { sendDismiss() })
            }
        }
    }

    /** "稍后"：发广播记日志后关闭页面，不取消通知、不静默、不改闹钟计划。 */
    private fun sendDismiss() {
        val intent = Intent(this, RestReminderReceiver::class.java).setAction(TimerConstants.ACTION_REST_DISMISS)
        sendBroadcast(intent)
        finish()
    }
}

@Composable
private fun RestReminderScreen(onDismiss: () -> Unit) {
    Scaffold(modifier = Modifier.fillMaxSize()) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("🌙", fontSize = 64.sp)
            Spacer(Modifier.height(16.dp))
            Text(
                text = "该休息了",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "已到休息提醒时间，检测到屏幕仍在使用。\n请放下手机休息。",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(40.dp))
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("稍后")
            }
        }
    }
}
