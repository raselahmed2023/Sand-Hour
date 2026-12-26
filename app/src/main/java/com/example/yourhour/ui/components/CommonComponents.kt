package com.example.yourhour.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.yourhour.AppSettingsState
import com.example.yourhour.AppUsageInfo
import com.example.yourhour.BedtimeLogic
import com.example.yourhour.MindfulBalanceResult
import com.example.yourhour.MindfulBalanceTier
import com.example.yourhour.MoodEntry
import com.example.yourhour.MoodLevel
import com.example.yourhour.OfflinePrayerCities
import com.example.yourhour.PrayerCalculationMethod
import com.example.yourhour.TimeMath
import com.example.yourhour.ui.theme.CalmSage
import com.example.yourhour.ui.theme.CozyDanger
import com.example.yourhour.ui.theme.CozyWarning
import com.example.yourhour.ui.theme.TerracottaPrimary
import com.example.yourhour.ui.theme.WarmSand
import kotlin.math.roundToInt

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
fun OverlayPrivacyDialog(
    onOpenOverlaySettings: () -> Unit,
    onContinueWithoutOverlay: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onContinueWithoutOverlay,
        icon = { Icon(Icons.Default.Layers, contentDescription = null) },
        title = { Text("Display Over Other Apps") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Sand Hour requests Android's \"Display over other apps\" permission solely to render:",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "• The calm \"Take a Breath\" pause screen when a limited app exceeds its daily limit.\n" +
                        "• The optional floating session timer pill over tracked apps.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CalmSage.copy(alpha = 0.14f))
                        .padding(10.dp)
                ) {
                    Text(
                        text = "100% private & offline: Sand Hour never reads screen contents, keystrokes, or accessibility data, and automatically hides overlays when the screen turns off.",
                        fontSize = 11.sp,
                        color = CalmSage
                    )
                }
                Text(
                    text = "If you skip this permission, Sand Hour gracefully falls back to gentle notification alerts at 50%, 80%, and 100%.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onOpenOverlaySettings) {
                Text("Grant Permission")
            }
        },
        dismissButton = {
            TextButton(onClick = onContinueWithoutOverlay) {
                Text("Keep Notification Alerts")
            }
        }
    )
}

@Composable
fun SettingsDialog(
    appSettings: AppSettingsState,
    hasOverlayPermission: Boolean,
    onToggleMindfulPause: (Boolean) -> Unit,
    onToggleFloatingPill: (Boolean) -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenPrayerSettings: () -> Unit,
    onOpenBedtimeSettings: () -> Unit,
    onExportJsonBackup: () -> Unit,
    onRestoreJsonBackup: () -> Unit,
    onExportCsvStats: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenExactAlarmSettings: (() -> Unit)?,
    onRefreshUsage: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
        title = { Text("Sand Hour Settings") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "MINDFUL OVERLAYS",
                    fontSize = 10.sp,
                    letterSpacing = 1.6.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Mindful Pause Overlay", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (hasOverlayPermission) {
                                "Calm breathing pause when limited apps exceed limit"
                            } else {
                                "Requires Display over other apps (falls back to notifications)"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = appSettings.mindfulPauseEnabled && hasOverlayPermission,
                        onCheckedChange = onToggleMindfulPause
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Floating Timer Pill", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Draggable session timer over tracked/limited apps",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = appSettings.floatingPillEnabled && hasOverlayPermission,
                        onCheckedChange = onToggleFloatingPill
                    )
                }

                if (!hasOverlayPermission) {
                    ListItem(
                        headlineContent = { Text("Display Over Other Apps") },
                        supportingContent = { Text("Optional: enable Mindful Pause & Floating Pill") },
                        leadingContent = { Icon(Icons.Default.Layers, contentDescription = null) },
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onOpenOverlaySettings()
                                onDismiss()
                            }
                    )
                }

                HorizontalDivider()
                Text(
                    text = "PRAYER & WIND-DOWN",
                    fontSize = 10.sp,
                    letterSpacing = 1.6.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ListItem(
                    headlineContent = { Text("Prayer Times & Location") },
                    supportingContent = {
                        val madhab = if (appSettings.prayerHanafiAsr) "Hanafi" else "Shafi"
                        val method = PrayerCalculationMethod.fromName(appSettings.prayerMethodName).name
                        Text("${appSettings.prayerCityName} · $method · $madhab")
                    },
                    leadingContent = { Icon(Icons.Default.Mosque, contentDescription = null) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onDismiss()
                            onOpenPrayerSettings()
                        }
                )
                ListItem(
                    headlineContent = { Text("Bedtime Wind-Down") },
                    supportingContent = {
                        Text(
                            if (appSettings.bedtimeEnabled) {
                                "Active ${BedtimeLogic.formatWindow(appSettings.bedtimeStartHour, appSettings.bedtimeStartMinute, appSettings.bedtimeEndHour, appSettings.bedtimeEndMinute)}"
                            } else {
                                "Off · tap to configure wind-down hours"
                            }
                        )
                    },
                    leadingContent = { Icon(Icons.Default.Bedtime, contentDescription = null) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onDismiss()
                            onOpenBedtimeSettings()
                        }
                )

                HorizontalDivider()
                Text(
                    text = "BACKUP & EXPORT (LOCAL)",
                    fontSize = 10.sp,
                    letterSpacing = 1.6.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ListItem(
                    headlineContent = { Text("Backup All Data (JSON)") },
                    supportingContent = { Text("Save goals, limits, habits, moods & todos locally") },
                    leadingContent = { Icon(Icons.Default.Backup, contentDescription = null) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onDismiss()
                            onExportJsonBackup()
                        }
                )
                ListItem(
                    headlineContent = { Text("Restore Backup (JSON)") },
                    supportingContent = { Text("Validate & restore from a saved JSON backup") },
                    leadingContent = { Icon(Icons.Default.Restore, contentDescription = null) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onDismiss()
                            onRestoreJsonBackup()
                        }
                )
                ListItem(
                    headlineContent = { Text("Export Stats History (CSV)") },
                    supportingContent = { Text("Screen time, pickups, moods & habits spreadsheet") },
                    leadingContent = { Icon(Icons.Default.Download, contentDescription = null) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onDismiss()
                            onExportCsvStats()
                        }
                )

                HorizontalDivider()
                Text(
                    text = "SYSTEM & PERMISSIONS",
                    fontSize = 10.sp,
                    letterSpacing = 1.6.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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

@Composable
fun PrayerSettingsDialog(
    appSettings: AppSettingsState,
    onSave: (
        cityName: String,
        latitude: Double,
        longitude: Double,
        methodName: String,
        hanafiAsr: Boolean,
        remindersEnabled: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var cityName by remember { mutableStateOf(appSettings.prayerCityName) }
    var latText by remember { mutableStateOf(appSettings.prayerLatitude.toString()) }
    var lonText by remember { mutableStateOf(appSettings.prayerLongitude.toString()) }
    var selectedMethod by remember { mutableStateOf(PrayerCalculationMethod.fromName(appSettings.prayerMethodName)) }
    var hanafiAsr by remember { mutableStateOf(appSettings.prayerHanafiAsr) }
    var remindersEnabled by remember { mutableStateOf(appSettings.prayerRemindersEnabled) }

    val parsedLat = latText.toDoubleOrNull()
    val parsedLon = lonText.toDoubleOrNull()
    val validCoords = parsedLat != null && parsedLat in -89.9..89.9 &&
        parsedLon != null && parsedLon in -180.0..180.0

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Mosque, contentDescription = null) },
        title = { Text("Offline Prayer Times") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "100% offline astronomical calculation — choose a preset city or enter coordinates.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OfflinePrayerCities.presets.forEach { preset ->
                        val isSelected = cityName.equals(preset.name, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                cityName = preset.name
                                latText = preset.latitude.toString()
                                lonText = preset.longitude.toString()
                                selectedMethod = preset.defaultMethod
                                hanafiAsr = preset.defaultHanafi
                            },
                            label = { Text(preset.name, fontSize = 11.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = cityName,
                    onValueChange = { cityName = it },
                    label = { Text("City Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it },
                        label = { Text("Latitude") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lonText,
                        onValueChange = { lonText = it },
                        label = { Text("Longitude") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Calculation Method", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PrayerCalculationMethod.entries.forEach { method ->
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method },
                            label = { Text(method.displayName, fontSize = 11.sp) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hanafi Asr (2× shadow)", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = if (hanafiAsr) "Hanafi timing active" else "Shafi / Standard timing active",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = hanafiAsr, onCheckedChange = { hanafiAsr = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Gentle Wakt Reminders", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = "Offline notification when each prayer begins",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = remindersEnabled, onCheckedChange = { remindersEnabled = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = validCoords,
                onClick = {
                    if (parsedLat != null && parsedLon != null) {
                        onSave(
                            cityName,
                            parsedLat,
                            parsedLon,
                            selectedMethod.name,
                            hanafiAsr,
                            remindersEnabled
                        )
                        onDismiss()
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun BedtimeSettingsDialog(
    appSettings: AppSettingsState,
    onSave: (
        enabled: Boolean,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var enabled by remember { mutableStateOf(appSettings.bedtimeEnabled) }
    var startHour by remember { mutableStateOf(appSettings.bedtimeStartHour) }
    var startMinute by remember { mutableStateOf(appSettings.bedtimeStartMinute) }
    var endHour by remember { mutableStateOf(appSettings.bedtimeEndHour) }
    var endMinute by remember { mutableStateOf(appSettings.bedtimeEndMinute) }
    // Equal times make an empty window, so the reminder would never appear
    val isEmptyWindow = startHour == endHour && startMinute == endMinute

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Bedtime, contentDescription = null) },
        title = { Text("Bedtime Wind-Down") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable Wind-Down Mode", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Shows an evening card & reminder to plan tomorrow's Top 3 To-Dos",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Bedtime Starts", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { startHour = (startHour + 23) % 24 },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text("-") }
                        Text(
                            text = BedtimeLogic.formatTime24To12(startHour, startMinute),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = WarmSand
                        )
                        OutlinedButton(
                            onClick = { startHour = (startHour + 1) % 24 },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text("+") }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Wake Time", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { endHour = (endHour + 23) % 24 },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text("-") }
                        Text(
                            text = BedtimeLogic.formatTime24To12(endHour, endMinute),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = CalmSage
                        )
                        OutlinedButton(
                            onClick = { endHour = (endHour + 1) % 24 },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text("+") }
                    }
                }

                if (enabled && isEmptyWindow) {
                    Text(
                        text = "Choose a wake time different from your bedtime.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !enabled || !isEmptyWindow,
                onClick = {
                    onSave(enabled, startHour, startMinute, endHour, endMinute)
                    onDismiss()
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun DailyMoodCheckInCard(
    todayMood: MoodEntry?,
    cardBg: Color,
    onSaveMood: (MoodLevel, String) -> Unit
) {
    var showNoteDialog by remember { mutableStateOf(false) }
    var pendingMood by remember { mutableStateOf(todayMood?.mood ?: MoodLevel.GOOD) }
    var noteInput by remember { mutableStateOf(todayMood?.note.orEmpty()) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (todayMood != null) {
                            "Today feels ${todayMood.mood.label}"
                        } else {
                            "How does today feel?"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!todayMood?.note.isNullOrBlank()) {
                        Text(
                            text = "\"${todayMood?.note}\"",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = if (todayMood?.note.isNullOrBlank()) "+ Note" else "Edit note",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TerracottaPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            pendingMood = todayMood?.mood ?: MoodLevel.GOOD
                            noteInput = todayMood?.note.orEmpty()
                            showNoteDialog = true
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MoodLevel.entries.forEach { level ->
                    val selected = todayMood?.mood == level
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) TerracottaPrimary.copy(alpha = 0.2f)
                                else MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) TerracottaPrimary else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                onSaveMood(level, todayMood?.note.orEmpty())
                            }
                            .padding(vertical = 8.dp)
                    ) {
                        Text(level.emoji, fontSize = 18.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = level.label,
                            fontSize = 9.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) TerracottaPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    if (level != MoodLevel.DRAINED) {
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                }
            }
        }
    }

    if (showNoteDialog) {
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text("1-Line Mood Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MoodLevel.entries.forEach { level ->
                            val selected = pendingMood == level
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) TerracottaPrimary.copy(alpha = 0.25f)
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                    .clickable { pendingMood = level },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(level.emoji, fontSize = 18.sp)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it.take(120) },
                        label = { Text("Short note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveMood(pendingMood, noteInput)
                    showNoteDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun BedtimeWindDownCard(
    windowLabel: String,
    cardBg: Color,
    onPlanTomorrowTop3: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, WarmSand.copy(alpha = 0.35f), RoundedCornerShape(18.dp)),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "🌙 BEDTIME WIND-DOWN · $windowLabel",
                    fontSize = 10.sp,
                    letterSpacing = 1.2.sp,
                    color = WarmSand,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Ease off your screen and set tomorrow's Top 3 priorities.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Button(
                onClick = onPlanTomorrowTop3,
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text("Top 3", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

fun balanceTierColor(tier: MindfulBalanceTier): Color = when (tier) {
    MindfulBalanceTier.GROUNDED -> CalmSage
    MindfulBalanceTier.MINDFUL -> CalmSage.copy(alpha = 0.88f)
    MindfulBalanceTier.BALANCED -> WarmSand
    MindfulBalanceTier.DRIFTING -> CozyWarning
    MindfulBalanceTier.DISTRACTED -> TerracottaPrimary
    MindfulBalanceTier.OVERLOADED -> CozyDanger
}

@Composable
fun MindfulBalanceBadge(
    tier: MindfulBalanceTier,
    score: Int,
    modifier: Modifier = Modifier
) {
    val color = balanceTierColor(tier)
    Row(
        modifier = modifier
            .background(color.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(50))
                .background(color)
        )
        Text(
            text = "${tier.label} · $score/100",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}

@Composable
fun PickupAndBreakRow(
    pickupCount: Int,
    longestBreakMillis: Long,
    avgDailyPickups: Float,
    cardBg: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier.weight(1f),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "PICKUPS TODAY",
                    fontSize = 10.sp,
                    letterSpacing = 1.6.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "$pickupCount",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = WarmSand
                )
                Spacer(modifier = Modifier.height(2.dp))
                val avgText = if (avgDailyPickups > 0f) {
                    "unlocks · ${avgDailyPickups.roundToInt()}/day avg"
                } else {
                    "phone unlocks"
                }
                Text(
                    text = avgText,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Card(
            modifier = Modifier.weight(1f),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "LONGEST BREAK",
                    fontSize = 10.sp,
                    letterSpacing = 1.6.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = TimeMath.formatDuration(longestBreakMillis),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CalmSage
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "longest phone-free gap",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun MindfulBalanceCard(
    balance: MindfulBalanceResult,
    cardBg: Color
) {
    val tierColor = balanceTierColor(balance.tier)
    val tiers = MindfulBalanceTier.entries

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "MINDFUL BALANCE",
                        fontSize = 10.sp,
                        letterSpacing = 2.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = balance.tier.summary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                MindfulBalanceBadge(tier = balance.tier, score = balance.score)
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                tiers.forEach { t ->
                    val isCurrent = t == balance.tier
                    val barColor = balanceTierColor(t)
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (isCurrent) 8.dp else 5.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (isCurrent) barColor else barColor.copy(alpha = 0.24f)
                                )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = t.label.take(5),
                            fontSize = 8.sp,
                            color = if (isCurrent) barColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = balance.tier.guidance,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "7d rolling (${balance.daysEvaluated}d): ${TimeMath.formatFractionalHours(balance.avgDailyHours)}/day · ${balance.avgDailyPickups.roundToInt()} pickups/day",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = tierColor
            )
        }
    }
}
