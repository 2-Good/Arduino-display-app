package com.oledmusicbridge.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oledmusicbridge.app.model.NowPlayingInfo
import com.oledmusicbridge.app.model.OledDisplayMode
import com.oledmusicbridge.app.model.PlaybackState
import com.oledmusicbridge.app.model.UsbConnectionState
import com.oledmusicbridge.app.ui.theme.BridgeColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun OledPreviewCard(
    nowPlaying: NowPlayingInfo,
    usbState: UsbConnectionState,
    oledMode: OledDisplayMode,
    onSelectOledMode: (OledDisplayMode) -> Unit
) {
    val textMeasurer = rememberTextMeasurer()
    var marqueeOffset by remember { mutableIntStateOf(0) }

    val animTransition = rememberInfiniteTransition(label = "oledViz")
    val vizPhase by animTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "oledVizPhase"
    )

    val displayTitle = if (nowPlaying.isActive) {
        nowPlaying.title.ifBlank { "Unknown Track" }
    } else {
        "OLED Music Bridge"
    }
    val displayArtist = if (nowPlaying.isActive) {
        nowPlaying.artist.ifBlank { "Unknown Artist" }
    } else {
        "Waiting for audio..."
    }

    LaunchedEffect(displayTitle, nowPlaying.state) {
        marqueeOffset = 0
        if (displayTitle.length > 18) {
            delay(900L)
            while (true) {
                marqueeOffset = (marqueeOffset + 1) % (displayTitle.length + 4)
                delay(220L)
            }
        }
    }

    val scrolledTitle = if (displayTitle.length > 18) {
        val padded = "$displayTitle    $displayTitle"
        padded.drop(marqueeOffset).take(18)
    } else {
        displayTitle
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = BridgeColors.CardNavy),
        border = BorderStroke(1.dp, BridgeColors.BorderNavy)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SSD1306 128×64 OLED Preview",
                    style = MaterialTheme.typography.titleMedium,
                    color = BridgeColors.TextPrimary
                )
                Text(
                    text = "0.96\" I2C",
                    style = MaterialTheme.typography.labelMedium,
                    color = BridgeColors.CyanSoft
                )
            }

            // OLED Hardware Layout Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OledDisplayMode.entries.forEach { mode ->
                    FilterChip(
                        selected = oledMode == mode,
                        onClick = { onSelectOledMode(mode) },
                        label = { Text(mode.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BridgeColors.ElectricBlue,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0A0F1A))
                    .border(2.dp, Color(0xFF1F2B42), RoundedCornerShape(14.dp))
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(BridgeColors.OledScreenBg)
                ) {
                    val w = size.width
                    val h = size.height
                    val px = w / 128f
                    val py = h / 64f
                    val ink = BridgeColors.OledPixelCyan
                    val isPlaying = nowPlaying.state == PlaybackState.PLAYING

                    val usbLabel = if (usbState is UsbConnectionState.Connected) "USB:OK" else "USB:--"
                    val stateLabel = when (nowPlaying.state) {
                        PlaybackState.PLAYING -> "PLAY"
                        PlaybackState.PAUSED -> "PAUSE"
                        PlaybackState.STOPPED -> "IDLE"
                    }

                    if (oledMode == OledDisplayMode.STAGE) {
                        // Inverted top bar
                        drawRect(ink, Offset(0f, 0f), Size(w, 11 * py))
                        drawText(
                            textMeasurer = textMeasurer,
                            text = usbLabel,
                            topLeft = Offset(2 * px, 1 * py),
                            style = TextStyle(
                                color = BridgeColors.OledScreenBg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        drawText(
                            textMeasurer = textMeasurer,
                            text = stateLabel,
                            topLeft = Offset(92 * px, 1 * py),
                            style = TextStyle(
                                color = BridgeColors.OledScreenBg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )

                        // Bold title
                        drawText(
                            textMeasurer = textMeasurer,
                            text = scrolledTitle,
                            topLeft = Offset(2 * px, 15 * py),
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            style = TextStyle(
                                color = ink,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        drawText(
                            textMeasurer = textMeasurer,
                            text = displayArtist.take(20),
                            topLeft = Offset(2 * px, 35 * py),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = ink.copy(alpha = 0.9f),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                        )
                    } else {
                        // Top bar (Classic & Spectrum)
                        drawText(
                            textMeasurer = textMeasurer,
                            text = usbLabel,
                            topLeft = Offset(2 * px, 1 * py),
                            style = TextStyle(
                                color = ink,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                        drawText(
                            textMeasurer = textMeasurer,
                            text = stateLabel,
                            topLeft = Offset(90 * px, 1 * py),
                            style = TextStyle(
                                color = ink,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp
                            )
                        )
                        when (nowPlaying.state) {
                            PlaybackState.PLAYING -> {
                                val path = Path().apply {
                                    moveTo(78 * px, 2 * py)
                                    lineTo(84 * px, 5.5f * py)
                                    lineTo(78 * px, 9 * py)
                                    close()
                                }
                                drawPath(path = path, color = ink)
                            }
                            PlaybackState.PAUSED -> {
                                drawRect(ink, Offset(78 * px, 2 * py), Size(2 * px, 7 * py))
                                drawRect(ink, Offset(82 * px, 2 * py), Size(2 * px, 7 * py))
                            }
                            PlaybackState.STOPPED -> {
                                drawRect(ink, Offset(78 * px, 2.5f * py), Size(6 * px, 6 * py))
                            }
                        }

                        drawLine(
                            color = ink.copy(alpha = 0.85f),
                            start = Offset(0f, 12 * py),
                            end = Offset(w, 12 * py),
                            strokeWidth = 1.2f * py
                        )

                        drawText(
                            textMeasurer = textMeasurer,
                            text = scrolledTitle,
                            topLeft = Offset(2 * px, 15 * py),
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            style = TextStyle(
                                color = ink,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )

                        drawText(
                            textMeasurer = textMeasurer,
                            text = displayArtist.take(20),
                            topLeft = Offset(2 * px, 29 * py),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = ink.copy(alpha = 0.9f),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.5.sp
                            )
                        )

                        if (oledMode == OledDisplayMode.SPECTRUM) {
                            // 12 monochrome equalizer bars (x: 2..66, y: 40..52)
                            for (b in 0 until 12) {
                                val barLevel = if (isPlaying) {
                                    (2 + (abs(sin(vizPhase + b * 0.6f)) * 10)).toFloat()
                                } else {
                                    2f
                                }
                                drawRect(
                                    color = ink,
                                    topLeft = Offset((2 + b * 5) * px, (52f - barLevel) * py),
                                    size = Size(3.5f * px, barLevel * py)
                                )
                            }
                            // Right-aligned timestamp
                            drawText(
                                textMeasurer = textMeasurer,
                                text = formatDurationMs(nowPlaying.positionMs),
                                topLeft = Offset(84 * px, 42 * py),
                                style = TextStyle(
                                    color = ink,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp
                                )
                            )
                        } else {
                            val timeText = "${formatDurationMs(nowPlaying.positionMs)} / " +
                                if (nowPlaying.durationMs > 0L) formatDurationMs(nowPlaying.durationMs) else "--:--"
                            drawText(
                                textMeasurer = textMeasurer,
                                text = timeText,
                                topLeft = Offset(2 * px, 43 * py),
                                style = TextStyle(
                                    color = ink,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp
                                )
                            )
                        }
                    }

                    // Progress bar (all modes)
                    val barLeft = 2 * px
                    val barTop = 55 * py
                    val barW = 124 * px
                    val barH = 7 * py
                    drawRoundRect(
                        color = ink,
                        topLeft = Offset(barLeft, barTop),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(1.5f * px, 1.5f * py),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f * py)
                    )
                    val ratio = if (nowPlaying.durationMs > 0L) {
                        (nowPlaying.positionMs.toFloat() / nowPlaying.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    if (ratio > 0f) {
                        drawRect(
                            color = ink,
                            topLeft = Offset(barLeft + 2 * px, barTop + 2 * py),
                            size = Size(((barW - 4 * px) * ratio).coerceAtLeast(1f), barH - 4 * py)
                        )
                    }
                }
            }
        }
    }
}
