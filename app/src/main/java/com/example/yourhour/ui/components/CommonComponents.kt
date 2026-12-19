package com.example.yourhour.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.yourhour.AppUsageInfo
import com.example.yourhour.TimeMath

@Composable
fun AppIconAvatar(
    packageName: String,
    appName: String,
    accentColor: Color,
    size: Dp = 40.dp
) {
    val context = LocalContext.current
    val bitmap = remember(packageName) {
        try {
            context.packageManager.getApplicationIcon(packageName).toBitmap(96, 96).asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = appName,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(10.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(10.dp))
                .background(accentColor.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = appName.take(1).uppercase(),
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
        }
    }
}

@Composable
fun AppUsageRowCard(
    app: AppUsageInfo,
    totalTime: Long,
    cardBg: Color,
    trackColor: Color,
    defaultAccent: Color,
    warningAccent: Color,
    dangerAccent: Color
) {
    val percentage = if (totalTime > 0L) (app.usageTime.toFloat() / totalTime).coerceIn(0f, 1f) else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = percentage,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "appUsageProgress"
    )
    val barColor = when {
        percentage > 0.4f -> dangerAccent
        percentage > 0.2f -> warningAccent
        else -> defaultAccent
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(40.dp)
                    .background(barColor, RoundedCornerShape(2.dp))
            )
            Spacer(modifier = Modifier.width(12.dp))
            AppIconAvatar(
                packageName = app.packageName,
                appName = app.appName,
                accentColor = defaultAccent,
                size = 40.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = app.appName,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = TimeMath.formatDuration(app.usageTime),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = barColor
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = barColor,
                    trackColor = trackColor
                )
            }
        }
    }
}

@Composable
fun StatCompareCard(
    title: String,
    currentLabel: String,
    currentValue: Float,
    prevLabel: String,
    prevValue: Float,
    accentColor: Color,
    goodColor: Color,
    warnColor: Color,
    cardBg: Color
) {
    val hasBaseline = prevValue > 0f
    val diffPct = if (hasBaseline) {
        ((currentValue - prevValue) / prevValue * 100f).toInt()
    } else {
        0
    }
    val (badgeText, statusText, badgeColor) = when {
        !hasBaseline -> Triple("No data", "Baseline building", Color.Gray)
        diffPct < 0 -> Triple("▼ ${-diffPct}%", "Better", goodColor)
        diffPct > 0 -> Triple("▲ ${diffPct}%", "More", warnColor)
        else -> Triple("0%", "Steady", accentColor)
    }
    val maxVal = maxOf(currentValue, prevValue, 1f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                StatBarColumn(currentLabel, currentValue, maxVal, accentColor)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .background(badgeColor.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = badgeText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(statusText, fontSize = 10.sp, color = badgeColor)
                }
                StatBarColumn(prevLabel, prevValue, maxVal, accentColor.copy(alpha = 0.45f))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${TimeMath.formatFractionalHours(currentValue)} avg/day",
                    fontSize = 11.sp,
                    color = accentColor
                )
                Text(
                    text = if (hasBaseline) "prev: ${TimeMath.formatFractionalHours(prevValue)}" else "prev: --",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun StatBarColumn(label: String, hours: Float, maxHours: Float, color: Color) {
    val targetH = ((hours / maxHours).coerceIn(0f, 1f) * 80f).dp.coerceAtLeast(6.dp)
    val barH by animateDpAsState(
        targetValue = targetH,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "statBarHeight"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom
    ) {
        Text(
            text = TimeMath.formatFractionalHours(hours),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(barH)
                .background(color, RoundedCornerShape(6.dp))
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun TimePickerColumn(
    label: String,
    onUp: () -> Unit,
    onDown: () -> Unit,
    display: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                .padding(4.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .clickable { onUp() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("▲", fontSize = 12.sp, color = accent)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = display,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .clickable { onDown() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("▼", fontSize = 12.sp, color = accent)
                }
            }
        }
    }
}

@Composable
fun MonitoringStatusDialog(
    hasNotificationPermission: Boolean,
    goalHours: Long,
    activeLimitsCount: Int,
    onOpenNotificationSettings: () -> Unit,
    onResetAlertFlags: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Notifications, contentDescription = null) },
        title = { Text("Alerts & Monitoring") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (hasNotificationPermission) {
                        "Notifications are enabled. You'll receive break reminders after 45m continuous use, goal alerts at 50% / 80% / 100%, and per-app limit warnings."
                    } else {
                        "Notification permission is currently disabled. Enable notifications so alerts, break reminders, and todo alarms can reach you."
                    },
                    fontSize = 13.sp
                )
                HorizontalDivider()
                Text("Daily goal: ${goalHours}h", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text("Active app limits: $activeLimitsCount", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onOpenNotificationSettings()
                onDismiss()
            }) {
                Text("Notification Settings")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = {
                    onResetAlertFlags()
                    onDismiss()
                }) {
                    Text("Reset Today")
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    )
}

@Composable
fun SettingsDialog(
    onOpenUsageAccess: () -> Unit,
    onOpenExactAlarmSettings: (() -> Unit)?,
    onRefreshUsage: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
        title = { Text("YourHour Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ListItem(
                    headlineContent = { Text("Usage Access Permission") },
                    supportingContent = { Text("Manage Android usage tracking access") },
                    leadingContent = { Icon(Icons.Default.Security, contentDescription = null) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onOpenUsageAccess()
                            onDismiss()
                        }
                )
                if (onOpenExactAlarmSettings != null) {
                    ListItem(
                        headlineContent = { Text("Alarms & Reminders") },
                        supportingContent = { Text("Grant exact alarm scheduling for Life tasks") },
                        leadingContent = { Icon(Icons.Default.Notifications, contentDescription = null) },
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onOpenExactAlarmSettings()
                                onDismiss()
                            }
                    )
                }
                ListItem(
                    headlineContent = { Text("Refresh Usage Data") },
                    supportingContent = { Text("Re-query UsageStatsManager right now") },
                    leadingContent = { Icon(Icons.Default.Refresh, contentDescription = null) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onRefreshUsage()
                            onDismiss()
                        }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}
