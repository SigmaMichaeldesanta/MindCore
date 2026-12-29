package com.mindcore.oss.alarm

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mindcore.oss.settings.ThemeMode
import com.mindcore.oss.settings.ThemePreferences
import com.mindcore.oss.ui.compose.navigation.UiThemeMode
import com.mindcore.oss.ui.compose.theme.MindCoreTheme
import com.mindcore.oss.ui.main.MainActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure Jetpack Compose full-screen alarm screen launched via `fullScreenIntent`
 * (like the Android Clock app). Zero custom XML layouts.
 */
class ReminderAlarmActivity : ComponentActivity() {

    private var screenshotId: Long = -1L
    private var alarmTitle: String = "Upcoming Reminder"
    private var alarmSnippet: String = "Scheduled memory reminder"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        readExtras(intent)
        val themeMode = when (ThemePreferences.getThemeMode(this)) {
            ThemeMode.DARK -> UiThemeMode.DARK
            ThemeMode.LIGHT -> UiThemeMode.LIGHT
            ThemeMode.SYSTEM -> UiThemeMode.SYSTEM
        }
        val dynamicEnabled = ThemePreferences.isMaterialYouEnabled(this)
        val snoozeMinutes = AlarmPreferences.getSnoozeMinutes(this)

        setContent {
            MindCoreTheme(
                themeMode = themeMode,
                dynamicThemeEnabled = dynamicEnabled
            ) {
                AlarmFullScreenContent(
                    title = alarmTitle,
                    snippet = alarmSnippet,
                    snoozeMinutes = snoozeMinutes,
                    showOpenMemory = screenshotId > 0L,
                    onSnooze = {
                        ReminderAlarmReceiver.stopActiveAlarm(applicationContext, screenshotId)
                        ReminderAlarmScheduler.snoozeAlarm(
                            context = applicationContext,
                            screenshotId = screenshotId,
                            title = alarmTitle,
                            snippet = alarmSnippet,
                            snoozeMinutes = snoozeMinutes
                        )
                        finish()
                    },
                    onDismiss = {
                        ReminderAlarmReceiver.stopActiveAlarm(applicationContext, screenshotId)
                        finish()
                    },
                    onOpenMemory = {
                        ReminderAlarmReceiver.stopActiveAlarm(applicationContext, screenshotId)
                        if (screenshotId > 0L) {
                            startActivity(
                                Intent(this, MainActivity::class.java).apply {
                                    putExtra(MainActivity.EXTRA_INITIAL_MEMORY_ID, screenshotId.toString())
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                }
                            )
                        }
                        finish()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtras(intent)
    }

    private fun readExtras(intent: Intent?) {
        if (intent == null) return
        screenshotId = intent.getLongExtra(ReminderAlarmReceiver.EXTRA_SCREENSHOT_ID, -1L)
        alarmTitle = intent.getStringExtra(ReminderAlarmReceiver.EXTRA_TITLE)
            .orEmpty().trim().ifBlank { "Upcoming Reminder" }
        val rawSnippet = intent.getStringExtra(ReminderAlarmReceiver.EXTRA_SNIPPET).orEmpty().trim()
        alarmSnippet = if (rawSnippet.isBlank() || rawSnippet.equals(alarmTitle, ignoreCase = true)) {
            "Reminder alarm · MindCore"
        } else {
            rawSnippet
        }
    }
}

@Composable
private fun AlarmFullScreenContent(
    title: String,
    snippet: String,
    snoozeMinutes: Int,
    showOpenMemory: Boolean,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
    onOpenMemory: () -> Unit
) {
    val timeLabel = remember {
        SimpleDateFormat(ThemePreferences.timePattern(), Locale.getDefault()).format(Date())
    }
    val dateLabel = remember {
        SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(modifier = Modifier.height(24.dp))
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Alarm,
                        contentDescription = "Alarm",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(36.dp)
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 64.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = snippet,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (showOpenMemory) {
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(onClick = onOpenMemory) {
                            Text("View Memory")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                FilledTonalButton(
                    onClick = onSnooze,
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp),
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Snooze,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = "Snooze ${snoozeMinutes}m",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = "Dismiss",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
