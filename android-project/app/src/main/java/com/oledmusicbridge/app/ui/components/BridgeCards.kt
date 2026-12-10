package com.oledmusicbridge.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oledmusicbridge.app.model.NowPlayingInfo
import com.oledmusicbridge.app.model.PlaybackState
import com.oledmusicbridge.app.ui.theme.BridgeColors

@Composable
fun CleanNowPlayingCard(nowPlaying: NowPlayingInfo) {
    val hasTrack = nowPlaying.isActive
    val isPlaying = nowPlaying.state == PlaybackState.PLAYING

    val targetProgress = if (nowPlaying.durationMs > 0L) {
        (nowPlaying.positionMs.toFloat() / nowPlaying.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 350),
        label = "songProgress"
    )

    val shimmerTransition = rememberInfiniteTransition(label = "glowLine")
    val pulseSweep by shimmerTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "glowSweep"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = BridgeColors.CardNavy),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(
                    BridgeColors.CyanAccent.copy(alpha = if (isPlaying) 0.45f else 0.16f),
                    BridgeColors.BorderNavy
                )
            )
        )
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(
                            BridgeColors.ElevatedNavy.copy(alpha = 0.7f),
                            BridgeColors.CardNavy
                        )
                    )
                )
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Left: Song Name + Artist Name | Right: Proper Artwork Image
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (hasTrack) nowPlaying.title.ifBlank { "Untitled Song" }
                        else "Play any song",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = BridgeColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = if (hasTrack) nowPlaying.artist.ifBlank { "Unknown Artist" }
                        else "Waiting for music player",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                        color = BridgeColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    BridgeColors.ElectricBlue.copy(alpha = 0.35f),
                                    BridgeColors.DeepNavy
                                )
                            )
                        )
                        .border(
                            1.dp,
                            BridgeColors.CyanAccent.copy(alpha = if (hasTrack) 0.35f else 0.15f),
                            RoundedCornerShape(18.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = nowPlaying.artwork
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Song artwork",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = "No artwork",
                            tint = BridgeColors.CyanSoft,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
            }

            // Bottom: Glowing Moving Progress Line
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
            ) {
                val trackH = 4.dp.toPx()
                val cy = size.height / 2f
                val topY = cy - trackH / 2f

                // Track background
                drawRoundRect(
                    color = BridgeColors.ElevatedNavy,
                    topLeft = Offset(0f, topY),
                    size = Size(size.width, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )

                val fillW = (size.width * animatedProgress).coerceAtLeast(0f)
                if (fillW > 0f) {
                    // Subtle outer cyan glow under the active line
                    drawRoundRect(
                        color = BridgeColors.CyanAccent.copy(alpha = if (isPlaying) 0.28f else 0.12f),
                        topLeft = Offset(0f, topY - 3.dp.toPx()),
                        size = Size(fillW, trackH + 6.dp.toPx()),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )

                    // Active electric-blue to cyan progress line
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(BridgeColors.ElectricBlue, BridgeColors.CyanAccent),
                            startX = 0f,
                            endX = fillW.coerceAtLeast(1f)
                        ),
                        topLeft = Offset(0f, topY),
                        size = Size(fillW, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )

                    // Moving glowing pulse traveling along the filled progress line while playing
                    if (isPlaying && fillW > 12.dp.toPx()) {
                        val travelX = fillW * pulseSweep
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.9f),
                                    BridgeColors.CyanAccent.copy(alpha = 0.55f),
                                    Color.Transparent
                                ),
                                center = Offset(travelX, cy),
                                radius = 9.dp.toPx()
                            ),
                            radius = 9.dp.toPx(),
                            center = Offset(travelX, cy)
                        )
                    }

                    // Glowing tip at current song progress
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White,
                                BridgeColors.CyanAccent,
                                Color.Transparent
                            ),
                            center = Offset(fillW, cy),
                            radius = 7.dp.toPx()
                        ),
                        radius = 7.dp.toPx(),
                        center = Offset(fillW, cy)
                    )
                }
            }
        }
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
