package com.noorsalah.app.ui

import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.noorsalah.app.engine.QiblaCalculator
import com.noorsalah.app.sensors.CompassSensorManager
import com.noorsalah.app.ui.theme.SoftCoral
import com.noorsalah.app.ui.theme.WarmGold
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun QiblaScreen(
    state: SalahUiState,
    onOpenLocationPicker: () -> Unit
) {
    val context = LocalContext.current
    var azimuth by remember { mutableFloatStateOf(0f) }
    var sensorAvailable by remember { mutableStateOf(true) }
    var wasAligned by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val manager = CompassSensorManager(context) { deg ->
            azimuth = deg
        }
        sensorAvailable = manager.isAvailable
        if (sensorAvailable) {
            manager.start()
        }
        onDispose {
            manager.stop()
        }
    }

    val delta = QiblaCalculator.signedDeltaDegrees(azimuth, state.qiblaBearingDeg)
    val isAligned = abs(delta) <= 5.0

    // Gentle haptic pulse when user aligns phone with Qibla
    LaunchedEffect(isAligned) {
        if (isAligned && !wasAligned) {
            val vibrator = context.getSystemService(Vibrator::class.java)
            vibrator?.vibrate(VibrationEffect.createOneShot(40L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
        wasAligned = isAligned
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val outlineColor = MaterialTheme.colorScheme.outline
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val onSurface = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Qibla",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = state.settings.locationLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onOpenLocationPicker) {
                Text("Location")
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, outlineColor, RoundedCornerShape(24.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Alignment status pill
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isAligned) primaryColor else surfaceVariant
                ) {
                    val guidance = when {
                        isAligned -> "Aligned with Qibla ✓"
                        delta > 0 -> "Turn right ${abs(delta).roundToInt()}°"
                        else -> "Turn left ${abs(delta).roundToInt()}°"
                    }
                    Text(
                        text = guidance,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isAligned) Color.White else onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Live Rotating Compass Dial
                Box(
                    modifier = Modifier.size(250.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val radius = size.minDimension / 2f - 14.dp.toPx()

                        // Top phone-heading reference dot
                        drawCircle(
                            color = if (isAligned) primaryColor else outlineColor,
                            radius = 6.dp.toPx(),
                            center = Offset(center.x, 6.dp.toPx())
                        )

                        // Rotate compass face inversely to phone azimuth
                        rotate(degrees = -azimuth, pivot = center) {
                            drawCircle(
                                color = outlineColor,
                                radius = radius,
                                center = center,
                                style = Stroke(width = 2.dp.toPx())
                            )

                            // North tick marker (red)
                            drawLine(
                                color = SoftCoral,
                                start = Offset(center.x, center.y - radius),
                                end = Offset(center.x, center.y - radius + 16.dp.toPx()),
                                strokeWidth = 4.dp.toPx(),
                                cap = StrokeCap.Round
                            )

                            // E, S, W tick markers
                            listOf(90f, 180f, 270f).forEach { angle ->
                                rotate(degrees = angle, pivot = center) {
                                    drawLine(
                                        color = outlineColor,
                                        start = Offset(center.x, center.y - radius),
                                        end = Offset(center.x, center.y - radius + 10.dp.toPx()),
                                        strokeWidth = 2.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }

                            // Qibla pointer rotated to exact great-circle bearing
                            rotate(degrees = state.qiblaBearingDeg.toFloat(), pivot = center) {
                                val tipY = center.y - radius + 22.dp.toPx()
                                drawLine(
                                    color = primaryColor,
                                    start = center,
                                    end = Offset(center.x, tipY + 12.dp.toPx()),
                                    strokeWidth = 4.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                val arrow = Path().apply {
                                    moveTo(center.x, tipY)
                                    lineTo(center.x - 10.dp.toPx(), tipY + 18.dp.toPx())
                                    lineTo(center.x + 10.dp.toPx(), tipY + 18.dp.toPx())
                                    close()
                                }
                                drawPath(arrow, color = primaryColor)

                                // Minimal Kaaba accent square near arrow
                                drawRect(
                                    color = onSurface,
                                    topLeft = Offset(center.x - 7.dp.toPx(), tipY + 24.dp.toPx()),
                                    size = androidx.compose.ui.geometry.Size(14.dp.toPx(), 14.dp.toPx())
                                )
                                drawLine(
                                    color = WarmGold,
                                    start = Offset(center.x - 7.dp.toPx(), tipY + 28.dp.toPx()),
                                    end = Offset(center.x + 7.dp.toPx(), tipY + 28.dp.toPx()),
                                    strokeWidth = 2.dp.toPx()
                                )
                            }
                        }

                        drawCircle(color = onSurface, radius = 6.dp.toPx(), center = center)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    MetricPill(
                        label = "Qibla",
                        value = "${state.qiblaBearingDeg.roundToInt()}° ${QiblaCalculator.cardinalLabel(state.qiblaBearingDeg)}"
                    )
                    MetricPill(label = "Heading", value = "${azimuth.roundToInt()}°")
                    MetricPill(label = "Makkah", value = "${state.qiblaDistanceKm} km")
                }

                if (!sensorAvailable) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "No compass sensor detected — drag to preview heading:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = azimuth,
                        onValueChange = { azimuth = it },
                        valueRange = 0f..359f
                    )
                } else {
                    Text(
                        text = "Hold your phone flat and rotate until the emerald arrow points straight up.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricPill(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
    }
}
