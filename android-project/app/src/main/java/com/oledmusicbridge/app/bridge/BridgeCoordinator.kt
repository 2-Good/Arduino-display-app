package com.oledmusicbridge.app.bridge

import android.content.Context
import android.os.SystemClock
import com.oledmusicbridge.app.data.SettingsRepository
import com.oledmusicbridge.app.media.MediaBridgeStateHolder
import com.oledmusicbridge.app.model.BridgeSettings
import com.oledmusicbridge.app.model.NowPlayingInfo
import com.oledmusicbridge.app.model.PlaybackState
import com.oledmusicbridge.app.model.ProtocolLogEntry
import com.oledmusicbridge.app.model.SampleTrackPreset
import com.oledmusicbridge.app.model.UsbConnectionState
import com.oledmusicbridge.app.protocol.ProtocolSerializer
import com.oledmusicbridge.app.usb.UsbSerialBridgeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BridgeCoordinator(
    private val context: Context,
    val settingsRepository: SettingsRepository,
    val usbManager: UsbSerialBridgeManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.US)

    val samplePresets: List<SampleTrackPreset> = listOf(
        SampleTrackPreset(
            id = "midnight_drive",
            title = "Midnight Telemetry (Extended Mix)",
            artist = "Kavinsky & Neon Circuit",
            album = "OutRun Sessions",
            durationMs = 225_000L
        ),
        SampleTrackPreset(
            id = "unicode_city",
            title = "夜明けのシティライト (Tokyo FM Edit)",
            artist = "Ryūichi Sakamoto · Café",
            album = "Analog Dreams",
            durationMs = 198_000L
        ),
        SampleTrackPreset(
            id = "acoustic_wave",
            title = "Solaris Echo",
            artist = "Ólafur Arnalds",
            album = "re:member",
            durationMs = 264_000L
        )
    )

    private val _testModeEnabled = MutableStateFlow(false)
    val testModeEnabled: StateFlow<Boolean> = _testModeEnabled.asStateFlow()

    private val _testTrack = MutableStateFlow(
        NowPlayingInfo(
            packageName = "com.oledmusicbridge.test",
            appName = "Bridge Test Generator",
            title = samplePresets.first().title,
            artist = samplePresets.first().artist,
            album = samplePresets.first().album,
            durationMs = samplePresets.first().durationMs,
            positionMs = 84_000L,
            state = PlaybackState.PLAYING,
            updatedAtElapsedMs = SystemClock.elapsedRealtime(),
            hasRealPosition = true
        )
    )
    val testTrack: StateFlow<NowPlayingInfo> = _testTrack.asStateFlow()

    private val _effectiveNowPlaying = MutableStateFlow(NowPlayingInfo())
    val effectiveNowPlaying: StateFlow<NowPlayingInfo> = _effectiveNowPlaying.asStateFlow()

    private val _protocolLogs = MutableStateFlow<List<ProtocolLogEntry>>(emptyList())
    val protocolLogs: StateFlow<List<ProtocolLogEntry>> = _protocolLogs.asStateFlow()

    private var currentSettings = BridgeSettings()
    private var lastTransmittedKey: String = ""
    private var lastTransmitElapsedMs: Long = 0L

    init {
        MediaBridgeStateHolder.refreshPermissionState(context)

        scope.launch {
            settingsRepository.settingsFlow.collectLatest { settings ->
                val intervalChanged = currentSettings.updateIntervalMs != settings.updateIntervalMs
                val modeChanged = currentSettings.oledMode != settings.oledMode
                currentSettings = settings
                MediaBridgeStateHolder.updateSelectedAppFilter(settings.selectedAppPackage)
                usbManager.updateConfig(settings.baudRate, settings.autoConnectUsb)
                if (intervalChanged || modeChanged) {
                    lastTransmittedKey = ""
                    refreshEffectiveTrackAndMaybeTransmit(force = modeChanged)
                }
            }
        }

        scope.launch {
            usbManager.start(currentSettings.baudRate, currentSettings.autoConnectUsb)
        }

        scope.launch {
            usbManager.deviceReadyEvents.collectLatest {
                lastTransmittedKey = ""
                transmitSnapshotIfChanged(force = true)
            }
        }

        scope.launch {
            MediaBridgeStateHolder.nowPlaying.collectLatest {
                if (!_testModeEnabled.value) {
                    refreshEffectiveTrackAndMaybeTransmit()
                }
            }
        }

        scope.launch {
            while (isActive) {
                val interval = currentSettings.updateIntervalMs.coerceIn(500L, 5000L)
                if (_testModeEnabled.value) {
                    advanceTestTrackClock()
                }
                refreshEffectiveTrackAndMaybeTransmit()
                delay(interval.coerceAtMost(500L))
            }
        }
    }

    fun setTestModeEnabled(enabled: Boolean) {
        _testModeEnabled.value = enabled
        if (enabled) {
            _testTrack.value = _testTrack.value.copy(
                updatedAtElapsedMs = SystemClock.elapsedRealtime()
            )
        }
        lastTransmittedKey = ""
        scope.launch {
            refreshEffectiveTrackAndMaybeTransmit(force = true)
        }
    }

    fun selectSamplePreset(preset: SampleTrackPreset) {
        _testTrack.value = NowPlayingInfo(
            packageName = "com.oledmusicbridge.test",
            appName = "Bridge Test Generator",
            title = preset.title,
            artist = preset.artist,
            album = preset.album,
            durationMs = preset.durationMs,
            positionMs = 0L,
            state = PlaybackState.PLAYING,
            updatedAtElapsedMs = SystemClock.elapsedRealtime(),
            hasRealPosition = true
        )
        lastTransmittedKey = ""
        scope.launch {
            refreshEffectiveTrackAndMaybeTransmit(force = true)
        }
    }

    fun toggleTestPlayPause() {
        val current = _testTrack.value
        val nextState = if (current.state == PlaybackState.PLAYING) {
            PlaybackState.PAUSED
        } else {
            PlaybackState.PLAYING
        }
        _testTrack.value = current.copy(
            state = nextState,
            updatedAtElapsedMs = SystemClock.elapsedRealtime()
        )
        lastTransmittedKey = ""
        scope.launch {
            refreshEffectiveTrackAndMaybeTransmit(force = true)
        }
    }

    fun sendTestStopPacket() {
        _testTrack.value = _testTrack.value.copy(
            state = PlaybackState.STOPPED,
            positionMs = 0L,
            updatedAtElapsedMs = SystemClock.elapsedRealtime()
        )
        lastTransmittedKey = ""
        scope.launch {
            refreshEffectiveTrackAndMaybeTransmit(force = true)
        }
    }

    fun seekTestPosition(positionMs: Long) {
        val current = _testTrack.value
        val clamped = if (current.durationMs > 0L) {
            positionMs.coerceIn(0L, current.durationMs)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        _testTrack.value = current.copy(
            positionMs = clamped,
            updatedAtElapsedMs = SystemClock.elapsedRealtime()
        )
        lastTransmittedKey = ""
        scope.launch {
            refreshEffectiveTrackAndMaybeTransmit(force = true)
        }
    }

    private fun advanceTestTrackClock() {
        val current = _testTrack.value
        if (current.state != PlaybackState.PLAYING) return
        val now = SystemClock.elapsedRealtime()
        val delta = (now - current.updatedAtElapsedMs).coerceAtLeast(0L)
        if (delta <= 0L) return

        var nextPos = current.positionMs + delta
        if (current.durationMs > 0L && nextPos >= current.durationMs) {
            nextPos = 0L
        }
        _testTrack.value = current.copy(
            positionMs = nextPos,
            updatedAtElapsedMs = now
        )
    }

    private suspend fun refreshEffectiveTrackAndMaybeTransmit(force: Boolean = false) {
        val source = if (_testModeEnabled.value) {
            _testTrack.value
        } else {
            interpolateLiveTrack(MediaBridgeStateHolder.nowPlaying.value)
        }
        _effectiveNowPlaying.value = source
        com.oledmusicbridge.app.widget.MusicBridgeWidgetProvider.updateAllWidgets(context, source)
        transmitSnapshotIfChanged(force = force, snapshot = source)
    }

    private fun interpolateLiveTrack(raw: NowPlayingInfo): NowPlayingInfo {
        if (raw.state != PlaybackState.PLAYING || !raw.hasRealPosition || raw.updatedAtElapsedMs <= 0L) {
            return raw
        }
        val delta = (SystemClock.elapsedRealtime() - raw.updatedAtElapsedMs).coerceAtLeast(0L)
        val estimated = raw.positionMs + delta
        val clamped = if (raw.durationMs > 0L) estimated.coerceIn(0L, raw.durationMs) else estimated
        return raw.copy(positionMs = clamped)
    }

    private suspend fun transmitSnapshotIfChanged(
        force: Boolean = false,
        snapshot: NowPlayingInfo = _effectiveNowPlaying.value
    ) {
        val now = SystemClock.elapsedRealtime()
        val intervalMs = currentSettings.updateIntervalMs.coerceIn(500L, 5000L)

        val quantizedSec = snapshot.positionMs / 1000L
        val trackIdentity =
            "${snapshot.state.wireValue}|${snapshot.title}|${snapshot.artist}|${snapshot.durationMs}|${currentSettings.oledMode.wireValue}"
        val fullKey = "$trackIdentity|$quantizedSec"

        val metadataOrStateChanged = lastTransmittedKey.substringBeforeLast('|') != trackIdentity
        val positionTickDue = (now - lastTransmitElapsedMs) >= intervalMs && fullKey != lastTransmittedKey

        if (!force && !metadataOrStateChanged && !positionTickDue) {
            return
        }

        lastTransmittedKey = fullKey
        lastTransmitElapsedMs = now

        val payload = ProtocolSerializer.serializeTrack(snapshot, currentSettings.oledMode)
        val isUsbConnected = usbManager.connectionState.value is UsbConnectionState.Connected
        val delivered = if (isUsbConnected) {
            usbManager.writeLine(payload)
        } else {
            false
        }

        val entry = ProtocolLogEntry(
            timestampFormatted = timeFormatter.format(Date()),
            payload = payload.trimEnd('\n'),
            deliveredOverUsb = delivered
        )
        _protocolLogs.value = (listOf(entry) + _protocolLogs.value).take(25)
    }
}
