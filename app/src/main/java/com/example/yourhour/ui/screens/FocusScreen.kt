package com.example.yourhour.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.yourhour.FocusUiState
import com.example.yourhour.R
import com.example.yourhour.ui.theme.CozyWarning
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusScreen(
    state: FocusUiState,
    onSelectSessionView: (Boolean) -> Unit,
    onToggleRunning: () -> Unit,
    onResetPhase: () -> Unit,
    onSkipPhase: () -> Unit,
    onResetCycle: () -> Unit
) {
    val bg = MaterialTheme.colorScheme.background
    val cardBg = MaterialTheme.colorScheme.surfaceContainerLow
    val primaryAccent = MaterialTheme.colorScheme.primary
    val breakAccent = MaterialTheme.colorScheme.tertiary

    val flipRotation by animateFloatAsState(
        targetValue = if (state.isSessionView) 0f else 180f,
        animationSpec = tween(550, easing = FastOutSlowInEasing),
        label = "focusCardFlip"
    )
    val isFront = flipRotation <= 90f

    val minutes = state.remainingSeconds / 60
    val seconds = state.remainingSeconds % 60
    val activeColor = if (state.isWorkSession) primaryAccent else breakAccent
    val phaseLabel = when {
        state.isWorkSession -> "FOCUS · SESSION #${state.sessionCount + 1}"
        state.sessionCount > 0 && state.sessionCount % 4 == 0 -> "LONG BREAK"
        else -> "SHORT BREAK"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.focus_title),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            color = primaryAccent
                        )
                        Text(
                            text = "Completed sessions: ${state.sessionCount}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (state.sessionCount > 0 || !state.isWorkSession) {
                        TextButton(onClick = onResetCycle) {
                            Text("Reset Cycle", fontSize = 12.sp)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = bg)
            )
        },
        containerColor = bg
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardBg)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    .padding(4.dp)
            ) {
                listOf(
                    stringResource(R.string.focus_session_tab) to true,
                    stringResource(R.string.focus_clock_tab) to false
                ).forEach { (label, isSession) ->
                    val selected = state.isSessionView == isSession
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) primaryAccent else Color.Transparent)
                            .clickable { onSelectSessionView(isSession) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .graphicsLayer {
                        rotationY = flipRotation
                        cameraDistance = 12f * density
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isFront) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Text(
                            text = phaseLabel,
                            fontSize = 11.sp,
                            letterSpacing = 3.sp,
                            color = activeColor,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        FlipClock(minutes = minutes, seconds = seconds, separatorColor = activeColor)
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationY = 180f }
                    ) {
                        Text(
                            text = "NOW",
                            fontSize = 11.sp,
                            letterSpacing = 4.sp,
                            color = primaryAccent,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FlipDigitPair(state.clockHours)
                            Text(
                                text = ":",
                                fontSize = 48.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = primaryAccent.copy(alpha = 0.65f),
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                            FlipDigitPair(state.clockMinutes)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FlipDigit(state.clockSeconds.getOrElse(0) { '0' }.toString())
                            FlipDigit(state.clockSeconds.getOrElse(1) { '0' }.toString())
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = state.dateLabel,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (state.isSessionView) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onToggleRunning,
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.isRunning) CozyWarning else activeColor
                        )
                    ) {
                        Text(
                            text = if (state.isRunning) {
                                stringResource(R.string.focus_pause)
                            } else {
                                stringResource(R.string.focus_start)
                            },
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }
                    OutlinedButton(
                        onClick = onResetPhase,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(stringResource(R.string.focus_reset), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onSkipPhase,
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(stringResource(R.string.focus_skip), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
fun FlipClock(minutes: Int, seconds: Int, separatorColor: Color) {
    val minStr = String.format(Locale.US, "%02d", minutes)
    val secStr = String.format(Locale.US, "%02d", seconds)
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FlipDigitPair(minStr)
        Text(
            text = ":",
            fontSize = 48.sp,
            fontWeight = FontWeight.ExtraBold,
            color = separatorColor.copy(alpha = 0.65f),
            modifier = Modifier.padding(bottom = 8.dp)
        )
        FlipDigitPair(secStr)
    }
}

@Composable
fun FlipDigitPair(value: String) {
    val d1 = value.getOrElse(0) { '0' }.toString()
    val d2 = value.getOrElse(1) { '0' }.toString()
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        FlipDigit(d1)
        FlipDigit(d2)
    }
}

@Composable
fun FlipDigit(digit: String) {
    val cardColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val borderColor = MaterialTheme.colorScheme.outlineVariant

    var displayedDigit by remember { mutableStateOf(digit) }
    val rotation = remember { Animatable(0f) }

    LaunchedEffect(digit) {
        if (digit == displayedDigit) return@LaunchedEffect
        rotation.animateTo(
            targetValue = 90f,
            animationSpec = tween(durationMillis = 110, easing = FastOutLinearInEasing)
        )
        displayedDigit = digit
        rotation.snapTo(-90f)
        rotation.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 140, easing = LinearOutSlowInEasing)
        )
    }

    val currentRot = rotation.value
    val depthShade = (abs(currentRot) / 90f) * 0.25f

    Box(
        modifier = Modifier
            .width(56.dp)
            .height(80.dp)
            .graphicsLayer {
                rotationX = currentRot
                cameraDistance = 14f * density
            }
            .clip(RoundedCornerShape(10.dp))
            .background(cardColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = depthShade))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.Black.copy(alpha = 0.45f))
                .align(Alignment.Center)
        )
        Text(
            text = displayedDigit,
            fontSize = 50.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            letterSpacing = (-2).sp
        )
    }
}
