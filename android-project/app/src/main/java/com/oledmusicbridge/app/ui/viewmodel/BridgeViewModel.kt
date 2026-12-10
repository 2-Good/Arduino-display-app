package com.oledmusicbridge.app.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.oledmusicbridge.app.OledBridgeApplication
import com.oledmusicbridge.app.media.MediaBridgeStateHolder
import com.oledmusicbridge.app.model.BridgeSettings
import com.oledmusicbridge.app.model.DetectedMusicApp
import com.oledmusicbridge.app.model.NowPlayingInfo
import com.oledmusicbridge.app.model.OledDisplayMode
import com.oledmusicbridge.app.model.ProtocolLogEntry
import com.oledmusicbridge.app.model.SampleTrackPreset
import com.oledmusicbridge.app.model.UsbConnectionState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BridgeUiState(
    val usbState: UsbConnectionState = UsbConnectionState.Disconnected,
    val nowPlaying: NowPlayingInfo = NowPlayingInfo(),
    val detectedApps: List<DetectedMusicApp> = emptyList(),
    val notificationPermissionGranted: Boolean = false,
    val listenerServiceConnected: Boolean = false,
    val usbHostSupported: Boolean = true,
    val settings: BridgeSettings = BridgeSettings(),
    val testModeEnabled: Boolean = false,
    val protocolLogs: List<ProtocolLogEntry> = emptyList(),
    val samplePresets: List<SampleTrackPreset> = emptyList()
)

class BridgeViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as OledBridgeApplication
    private val coordinator = app.bridgeCoordinator
    private val usbManager = app.usbSerialBridgeManager
    private val settingsRepo = app.settingsRepository

    private val usbHostSupported = application.packageManager
        .hasSystemFeature(PackageManager.FEATURE_USB_HOST)

    val uiState: StateFlow<BridgeUiState> = combine(
        usbManager.connectionState,
        coordinator.effectiveNowPlaying,
        MediaBridgeStateHolder.detectedApps,
        MediaBridgeStateHolder.permissionGranted,
        MediaBridgeStateHolder.listenerConnected,
        settingsRepo.settingsFlow,
        coordinator.testModeEnabled,
        coordinator.protocolLogs
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        BridgeUiState(
            usbState = values[0] as UsbConnectionState,
            nowPlaying = values[1] as NowPlayingInfo,
            detectedApps = values[2] as List<DetectedMusicApp>,
            notificationPermissionGranted = values[3] as Boolean,
            listenerServiceConnected = values[4] as Boolean,
            usbHostSupported = usbHostSupported,
            settings = values[5] as BridgeSettings,
            testModeEnabled = values[6] as Boolean,
            protocolLogs = values[7] as List<ProtocolLogEntry>,
            samplePresets = coordinator.samplePresets
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BridgeUiState(
            usbHostSupported = usbHostSupported,
            samplePresets = coordinator.samplePresets
        )
    )

    fun refreshPermissionsAndUsb(context: Context) {
        MediaBridgeStateHolder.refreshPermissionState(context)
        usbManager.scanConnectedDevices()
    }

    fun connectUsb() {
        usbManager.requestConnect()
    }

    fun disconnectUsb() {
        usbManager.disconnect(userInitiated = true)
    }

    fun setBaudRate(baudRate: Int) {
        viewModelScope.launch {
            settingsRepo.setBaudRate(baudRate)
        }
    }

    fun setUpdateIntervalMs(intervalMs: Long) {
        viewModelScope.launch {
            settingsRepo.setUpdateIntervalMs(intervalMs)
        }
    }

    fun setSelectedAppPackage(packageName: String?) {
        viewModelScope.launch {
            settingsRepo.setSelectedAppPackage(packageName)
        }
    }

    fun setAutoConnectUsb(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setAutoConnectUsb(enabled)
        }
    }

    fun setOledMode(mode: OledDisplayMode) {
        viewModelScope.launch {
            settingsRepo.setOledMode(mode)
        }
    }

    fun setTestModeEnabled(enabled: Boolean) {
        coordinator.setTestModeEnabled(enabled)
    }

    fun selectSamplePreset(preset: SampleTrackPreset) {
        coordinator.selectSamplePreset(preset)
    }

    fun toggleTestPlayPause() {
        coordinator.toggleTestPlayPause()
    }

    fun sendTestStop() {
        coordinator.sendTestStopPacket()
    }

    fun seekTestPosition(positionMs: Long) {
        coordinator.seekTestPosition(positionMs)
    }
}
