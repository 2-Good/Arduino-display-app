package com.oledmusicbridge.app.model

import android.graphics.Bitmap

enum class PlaybackState(val wireValue: String) {
    PLAYING("playing"),
    PAUSED("paused"),
    STOPPED("stopped")
}

enum class OledDisplayMode(val wireValue: String, val label: String) {
    SPECTRUM("spectrum", "Spectrum"),
    CLASSIC("classic", "Classic"),
    STAGE("stage", "Stage")
}

data class NowPlayingInfo(
    val packageName: String = "",
    val appName: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val state: PlaybackState = PlaybackState.STOPPED,
    val artwork: Bitmap? = null,
    val updatedAtElapsedMs: Long = 0L,
    val hasRealPosition: Boolean = false
) {
    val isActive: Boolean
        get() = state != PlaybackState.STOPPED && (title.isNotBlank() || artist.isNotBlank())
}

data class DetectedMusicApp(
    val packageName: String,
    val appName: String,
    val isPlaying: Boolean,
    val lastTrackSummary: String
)

data class UsbDeviceInfo(
    val deviceId: Int,
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val manufacturerName: String,
    val productName: String,
    val serialNumber: String,
    val driverLabel: String,
    val isArduinoUnoR3: Boolean
) {
    val vidPidHex: String
        get() = "0x%04X:0x%04X".format(vendorId, productId)
}

sealed interface UsbConnectionState {
    data object Disconnected : UsbConnectionState
    data class DeviceDetected(val device: UsbDeviceInfo, val hasPermission: Boolean) : UsbConnectionState
    data class Connecting(val device: UsbDeviceInfo) : UsbConnectionState
    data class Connected(val device: UsbDeviceInfo, val baudRate: Int) : UsbConnectionState
    data class Error(val message: String, val device: UsbDeviceInfo? = null) : UsbConnectionState
}

data class BridgeSettings(
    val baudRate: Int = 9600,
    val updateIntervalMs: Long = 1000L,
    val selectedAppPackage: String? = null,
    val autoConnectUsb: Boolean = true,
    val oledMode: OledDisplayMode = OledDisplayMode.SPECTRUM
)

data class ProtocolLogEntry(
    val timestampFormatted: String,
    val payload: String,
    val deliveredOverUsb: Boolean
)

data class SampleTrackPreset(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long
)
