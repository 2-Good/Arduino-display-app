package com.oledmusicbridge.app.media

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState as AndroidPlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.oledmusicbridge.app.model.DetectedMusicApp
import com.oledmusicbridge.app.model.NowPlayingInfo
import com.oledmusicbridge.app.model.PlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MusicNotificationListenerService : NotificationListenerService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaSessionManager: MediaSessionManager? = null
    private var listenerComponent: ComponentName? = null
    private val activeCallbacks = mutableMapOf<MediaSession.Token, Pair<MediaController, MediaController.Callback>>()
    private val knownAppsHistory = linkedMapOf<String, DetectedMusicApp>()
    private var filterJob: Job? = null

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        syncControllers(controllers ?: emptyList())
        rebuildAndEmitState()
    }

    override fun onCreate() {
        super.onCreate()
        listenerComponent = ComponentName(this, MusicNotificationListenerService::class.java)
        mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager

        filterJob = serviceScope.launch {
            MediaBridgeStateHolder.selectedAppFilter.collectLatest {
                rebuildAndEmitState()
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        MediaBridgeStateHolder.refreshPermissionState(this)
        MediaBridgeStateHolder.updateListenerConnected(true)
        registerSessionListenerSafely()
        rebuildAndEmitState()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        unregisterSessionListenerSafely()
        MediaBridgeStateHolder.updateListenerConnected(false)
        MediaBridgeStateHolder.refreshPermissionState(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        if (isMediaNotification(sbn)) {
            refreshActiveSessionsSafely()
            rebuildAndEmitState()
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        refreshActiveSessionsSafely()
        rebuildAndEmitState()
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterSessionListenerSafely()
        filterJob?.cancel()
        serviceScope.cancel()
    }

    private fun registerSessionListenerSafely() {
        val manager = mediaSessionManager ?: return
        val component = listenerComponent ?: return
        try {
            manager.removeOnActiveSessionsChangedListener(sessionsChangedListener)
            manager.addOnActiveSessionsChangedListener(sessionsChangedListener, component, mainHandler)
            val initial = manager.getActiveSessions(component)
            syncControllers(initial)
        } catch (_: SecurityException) {
            MediaBridgeStateHolder.updateListenerConnected(false)
            MediaBridgeStateHolder.refreshPermissionState(this)
        } catch (_: Exception) {
            // Keep notification-only fallback active if OEM restricts active sessions query
        }
    }

    private fun refreshActiveSessionsSafely() {
        val manager = mediaSessionManager ?: return
        val component = listenerComponent ?: return
        try {
            val sessions = manager.getActiveSessions(component)
            syncControllers(sessions)
        } catch (_: SecurityException) {
            MediaBridgeStateHolder.updateListenerConnected(false)
            MediaBridgeStateHolder.refreshPermissionState(this)
        } catch (_: Exception) {
            // Fallback to activeNotifications scan inside rebuildAndEmitState
        }
    }

    private fun unregisterSessionListenerSafely() {
        try {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        } catch (_: Exception) {
        }
        activeCallbacks.values.forEach { (controller, callback) ->
            try {
                controller.unregisterCallback(callback)
            } catch (_: Exception) {
            }
        }
        activeCallbacks.clear()
    }

    private fun syncControllers(controllers: List<MediaController>) {
        val activeTokens = controllers.map { it.sessionToken }.toSet()

        val staleTokens = activeCallbacks.keys.filter { it !in activeTokens }
        staleTokens.forEach { token ->
            activeCallbacks.remove(token)?.let { (controller, callback) ->
                try {
                    controller.unregisterCallback(callback)
                } catch (_: Exception) {
                }
            }
        }

        controllers.forEach { controller ->
            val token = controller.sessionToken
            if (!activeCallbacks.containsKey(token)) {
                val callback = object : MediaController.Callback() {
                    override fun onPlaybackStateChanged(state: AndroidPlaybackState?) {
                        rebuildAndEmitState()
                    }

                    override fun onMetadataChanged(metadata: MediaMetadata?) {
                        rebuildAndEmitState()
                    }

                    override fun onSessionDestroyed() {
                        activeCallbacks.remove(token)
                        rebuildAndEmitState()
                    }
                }
                try {
                    controller.registerCallback(callback, mainHandler)
                    activeCallbacks[token] = controller to callback
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun rebuildAndEmitState() {
        val candidates = mutableListOf<NowPlayingInfo>()

        val currentNotifications = try {
            activeNotifications?.toList().orEmpty()
        } catch (_: SecurityException) {
            MediaBridgeStateHolder.updateListenerConnected(false)
            MediaBridgeStateHolder.refreshPermissionState(this)
            return
        } catch (_: Exception) {
            emptyList()
        }

        val notificationByPackage = currentNotifications
            .filter { it.packageName != packageName && isMediaNotification(it) }
            .associateBy { it.packageName }

        // 1. Collect from active MediaControllers (primary source for rich metadata, duration, position)
        activeCallbacks.values.forEach { (controller, _) ->
            val pkg = controller.packageName ?: return@forEach
            if (pkg == packageName) return@forEach
            val matchingNotification = notificationByPackage[pkg]
            val parsed = extractFromController(controller, matchingNotification)
            if (parsed != null) {
                candidates += parsed
            }
        }

        // 2. Collect from standard media notifications whose player didn't expose an active MediaController
        val controllerPackages = candidates.map { it.packageName }.toSet()
        notificationByPackage.values.forEach { sbn ->
            if (sbn.packageName !in controllerPackages) {
                val controllerFromExtras = extractMediaToken(sbn.notification.extras)?.let { token ->
                    try {
                        MediaController(this, token)
                    } catch (_: Exception) {
                        null
                    }
                }
                val parsed = if (controllerFromExtras != null) {
                    extractFromController(controllerFromExtras, sbn)
                } else {
                    extractFromNotificationOnly(sbn)
                }
                if (parsed != null) {
                    candidates += parsed
                }
            }
        }

        // Update detected music applications registry dynamically (never hardcoded to any single player)
        val activeByPkg = candidates.associateBy { it.packageName }
        activeByPkg.forEach { (pkg, info) ->
            val summary = listOf(info.title, info.artist)
                .filter { it.isNotBlank() }
                .joinToString(" — ")
                .ifBlank { "Active media session" }
            knownAppsHistory[pkg] = DetectedMusicApp(
                packageName = pkg,
                appName = info.appName,
                isPlaying = info.state == PlaybackState.PLAYING,
                lastTrackSummary = summary
            )
        }
        knownAppsHistory.keys.forEach { pkg ->
            if (pkg !in activeByPkg) {
                knownAppsHistory[pkg]?.let { existing ->
                    knownAppsHistory[pkg] = existing.copy(isPlaying = false)
                }
            }
        }

        val selectedFilter = MediaBridgeStateHolder.selectedAppFilter.value
        val filteredCandidates = if (selectedFilter != null) {
            candidates.filter { it.packageName == selectedFilter }
        } else {
            candidates
        }

        val bestCandidate = filteredCandidates
            .sortedWith(
                compareByDescending<NowPlayingInfo> { it.state == PlaybackState.PLAYING }
                    .thenByDescending { it.state == PlaybackState.PAUSED }
                    .thenByDescending { it.title.isNotBlank() }
                    .thenByDescending { it.updatedAtElapsedMs }
            )
            .firstOrNull()
            ?: NowPlayingInfo(state = PlaybackState.STOPPED)

        MediaBridgeStateHolder.updateSnapshot(
            nowPlaying = bestCandidate,
            detectedApps = knownAppsHistory.values.toList().sortedByDescending { it.isPlaying }
        )
    }

    private fun extractFromController(
        controller: MediaController,
        sbn: StatusBarNotification?
    ): NowPlayingInfo? {
        val pkg = controller.packageName ?: return null
        val metadata = controller.metadata
        val pbState = controller.playbackState
        val extras = sbn?.notification?.extras

        val rawTitle = metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: ""

        val rawArtist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: ""

        val rawAlbum = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM)
            ?: extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
            ?: ""

        val mappedState = mapAndroidPlaybackState(pbState?.state, sbn)
        if (rawTitle.isBlank() && rawArtist.isBlank() && mappedState == PlaybackState.STOPPED) {
            return null
        }

        val duration = (metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L).coerceAtLeast(0L)
        val rawPos = pbState?.position ?: AndroidPlaybackState.PLAYBACK_POSITION_UNKNOWN
        val hasRealPos = rawPos >= 0L && rawPos != AndroidPlaybackState.PLAYBACK_POSITION_UNKNOWN

        val computedPosition = if (hasRealPos) {
            val basePos = rawPos.coerceAtLeast(0L)
            if (mappedState == PlaybackState.PLAYING && pbState != null && pbState.lastPositionUpdateTime > 0L) {
                val delta = (SystemClock.elapsedRealtime() - pbState.lastPositionUpdateTime).coerceAtLeast(0L)
                val speed = pbState.playbackSpeed.takeIf { it > 0f } ?: 1.0f
                val advanced = basePos + (delta * speed).toLong()
                if (duration > 0L) advanced.coerceIn(0L, duration) else advanced
            } else {
                if (duration > 0L) basePos.coerceIn(0L, duration) else basePos
            }
        } else {
            0L
        }

        val artwork = extractArtwork(metadata, sbn?.notification)

        return NowPlayingInfo(
            packageName = pkg,
            appName = resolveAppLabel(pkg),
            title = rawTitle.trim(),
            artist = rawArtist.trim(),
            album = rawAlbum.trim(),
            durationMs = duration,
            positionMs = computedPosition,
            state = mappedState,
            artwork = artwork,
            updatedAtElapsedMs = SystemClock.elapsedRealtime(),
            hasRealPosition = hasRealPos
        )
    }

    private fun extractFromNotificationOnly(sbn: StatusBarNotification): NowPlayingInfo? {
        val extras = sbn.notification.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val artist = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val album = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        if (title.isBlank() && artist.isBlank()) return null

        val inferredState = inferPlaybackStateFromNotification(sbn.notification)
        val artwork = extractArtwork(null, sbn.notification)

        return NowPlayingInfo(
            packageName = sbn.packageName,
            appName = resolveAppLabel(sbn.packageName),
            title = title,
            artist = artist,
            album = album,
            durationMs = 0L,
            positionMs = 0L,
            state = inferredState,
            artwork = artwork,
            updatedAtElapsedMs = SystemClock.elapsedRealtime(),
            hasRealPosition = false
        )
    }

    private fun mapAndroidPlaybackState(
        state: Int?,
        sbn: StatusBarNotification?
    ): PlaybackState {
        return when (state) {
            AndroidPlaybackState.STATE_PLAYING,
            AndroidPlaybackState.STATE_BUFFERING,
            AndroidPlaybackState.STATE_FAST_FORWARDING,
            AndroidPlaybackState.STATE_REWINDING -> PlaybackState.PLAYING

            AndroidPlaybackState.STATE_PAUSED,
            AndroidPlaybackState.STATE_CONNECTING -> PlaybackState.PAUSED

            AndroidPlaybackState.STATE_STOPPED,
            AndroidPlaybackState.STATE_NONE,
            AndroidPlaybackState.STATE_ERROR -> PlaybackState.STOPPED

            else -> {
                if (sbn != null) inferPlaybackStateFromNotification(sbn.notification)
                else PlaybackState.STOPPED
            }
        }
    }

    private fun inferPlaybackStateFromNotification(notification: Notification): PlaybackState {
        val actionsText = notification.actions
            ?.mapNotNull { it.title?.toString()?.lowercase() }
            .orEmpty()
        if (actionsText.any { it.contains("pause") }) return PlaybackState.PLAYING
        if (actionsText.any { it.contains("play") }) return PlaybackState.PAUSED
        return if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) {
            PlaybackState.PLAYING
        } else {
            PlaybackState.PAUSED
        }
    }

    private fun isMediaNotification(sbn: StatusBarNotification): Boolean {
        val notification = sbn.notification
        val extras = notification.extras ?: return false

        if (extractMediaToken(extras) != null) return true
        if (notification.category == Notification.CATEGORY_TRANSPORT) return true

        val template = extras.getString(Notification.EXTRA_TEMPLATE)
        if (template != null && template.contains("MediaStyle", ignoreCase = true)) {
            return true
        }

        val actionTitles = notification.actions
            ?.mapNotNull { it.title?.toString()?.lowercase() }
            .orEmpty()
        val hasTransportAction = actionTitles.any {
            it.contains("play") || it.contains("pause") || it.contains("next") || it.contains("previous")
        }
        return hasTransportAction && !extras.getCharSequence(Notification.EXTRA_TITLE).isNullOrBlank()
    }

    private fun extractMediaToken(extras: Bundle?): MediaSession.Token? {
        if (extras == null) return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
            } else {
                @Suppress("DEPRECATION")
                extras.getParcelable(Notification.EXTRA_MEDIA_SESSION)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractArtwork(metadata: MediaMetadata?, notification: Notification?): Bitmap? {
        val fromMeta = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        if (fromMeta != null) return fromMeta

        val largeIcon = notification?.getLargeIcon() ?: return null
        return iconToBitmap(largeIcon)
    }

    private fun iconToBitmap(icon: Icon): Bitmap? {
        return try {
            val drawable = icon.loadDrawable(this) ?: return null
            if (drawable is BitmapDrawable && drawable.bitmap != null) {
                return drawable.bitmap
            }
            val width = drawable.intrinsicWidth.coerceIn(48, 512)
            val height = drawable.intrinsicHeight.coerceIn(48, 512)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveAppLabel(pkg: String): String {
        return try {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(pkg, 0)
            }
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }
}
