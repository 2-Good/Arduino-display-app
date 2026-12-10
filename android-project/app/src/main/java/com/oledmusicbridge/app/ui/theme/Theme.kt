package com.oledmusicbridge.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object BridgeColors {
    val VoidBlack = Color(0xFF050811)
    val DeepNavy = Color(0xFF0B1120)
    val CardNavy = Color(0xFF0F172A)
    val ElevatedNavy = Color(0xFF16213A)
    val BorderNavy = Color(0xFF1E2D4D)
    val ElectricBlue = Color(0xFF2563EB)
    val CyanAccent = Color(0xFF00D2FF)
    val CyanSoft = Color(0xFF38BDF8)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
    val EmeraldActive = Color(0xFF10B981)
    val AmberWarn = Color(0xFFF59E0B)
    val CrimsonError = Color(0xFFEF4444)
    val OledScreenBg = Color(0xFF02060D)
    val OledPixelCyan = Color(0xFF4BE8FF)
}

private val BridgeDarkColorScheme = darkColorScheme(
    primary = BridgeColors.CyanAccent,
    onPrimary = BridgeColors.VoidBlack,
    primaryContainer = BridgeColors.ElectricBlue,
    onPrimaryContainer = Color.White,
    secondary = BridgeColors.ElectricBlue,
    onSecondary = Color.White,
    secondaryContainer = BridgeColors.ElevatedNavy,
    onSecondaryContainer = BridgeColors.TextPrimary,
    tertiary = BridgeColors.CyanSoft,
    background = BridgeColors.VoidBlack,
    onBackground = BridgeColors.TextPrimary,
    surface = BridgeColors.CardNavy,
    onSurface = BridgeColors.TextPrimary,
    surfaceVariant = BridgeColors.ElevatedNavy,
    onSurfaceVariant = BridgeColors.TextSecondary,
    outline = BridgeColors.BorderNavy,
    error = BridgeColors.CrimsonError,
    onError = Color.White
)

private val BridgeTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun OledMusicBridgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BridgeDarkColorScheme,
        typography = BridgeTypography,
        content = content
    )
}
