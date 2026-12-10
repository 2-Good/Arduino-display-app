package com.oledmusicbridge.app.media

import android.content.Context
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.oledmusicbridge.app.model.DetectedMusicApp
import com.oledmusicbridge.app.model.NowPlayingInfo
import com.oledmusicbridge.app.model.PlaybackState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object MediaBridgeStateHolder {

    private val _listenerConnected = MutableStateFlow(false)
    val listenerConnected: StateFlow<Boolean> = _listenerConnected.asStateFlow()

    private val _nowPlaying = MutableStateFlow(NowPlayingInfo())
    val nowPlaying: StateFlow<NowPlayingInfo> = _nowPlaying.asStateFlow()

    private val _detectedApps = MutableStateFlow<List<DetectedMusicApp>>(emptyList())
    val detectedApps: StateFlow<List<DetectedMusicApp>> = _detectedApps.asStateFlow()

    private val _selectedAppFilter = MutableStateFlow<String?>(null)
    val selectedAppFilter: StateFlow<String?> = _selectedAppFilter.asStateFlow()

    private val _permissionGranted = MutableStateFlow(false)
    val permissionGranted: StateFlow<Boolean> = _permissionGranted.asStateFlow()

    fun updateListenerConnected(connected: Boolean) {
        _listenerConnected.value = connected
        if (!connected) {
            _nowPlaying.value = NowPlayingInfo(state = PlaybackState.STOPPED)
        }
    }

    fun updateSelectedAppFilter(packageName: String?) {
        _selectedAppFilter.value = packageName?.takeIf { it.isNotBlank() }
    }

    fun updateSnapshot(
        nowPlaying: NowPlayingInfo,
        detectedApps: List<DetectedMusicApp>
    ) {
        _nowPlaying.value = nowPlaying
        _detectedApps.value = detectedApps
    }

    fun clearPlayback() {
        _nowPlaying.value = NowPlayingInfo(state = PlaybackState.STOPPED)
    }

    fun refreshPermissionState(context: Context): Boolean {
        val enabledViaCompat = try {
            NotificationManagerCompat
                .getEnabledListenerPackages(context)
                .contains(context.packageName)
        } catch (_: Exception) {
            false
        }

        val enabledViaSecure = try {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            )
            flat?.contains(context.packageName) == true
        } catch (_: Exception) {
            false
        }

        val granted = enabledViaCompat || enabledViaSecure
        _permissionGranted.value = granted
        if (!granted) {
            _listenerConnected.value = false
            _nowPlaying.value = NowPlayingInfo(state = PlaybackState.STOPPED)
        }
        return granted
    }
}
