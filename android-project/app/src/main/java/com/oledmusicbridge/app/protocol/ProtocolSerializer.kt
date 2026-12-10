package com.oledmusicbridge.app.protocol

import com.oledmusicbridge.app.model.NowPlayingInfo
import com.oledmusicbridge.app.model.OledDisplayMode
import com.oledmusicbridge.app.model.PlaybackState
import org.json.JSONObject

object ProtocolSerializer {

    private const val MAX_TITLE_CHARS = 96
    private const val MAX_ARTIST_CHARS = 64

    fun serializeTrack(
        track: NowPlayingInfo,
        oledMode: OledDisplayMode = OledDisplayMode.SPECTRUM
    ): String {
        if (!track.isActive || track.state == PlaybackState.STOPPED) {
            return serializeStop()
        }

        val cleanTitle = sanitizeField(track.title, MAX_TITLE_CHARS).ifBlank { "Unknown Track" }
        val cleanArtist = sanitizeField(track.artist, MAX_ARTIST_CHARS).ifBlank { "Unknown Artist" }
        val safeDuration = track.durationMs.coerceAtLeast(0L)
        val safePosition = if (safeDuration > 0L) {
            track.positionMs.coerceIn(0L, safeDuration)
        } else {
            track.positionMs.coerceAtLeast(0L)
        }

        val json = JSONObject().apply {
            put("type", "track")
            put("title", cleanTitle)
            put("artist", cleanArtist)
            put("duration", safeDuration)
            put("position", safePosition)
            put("state", track.state.wireValue)
            put("mode", oledMode.wireValue)
        }
        return json.toString() + "\n"
    }

    fun serializeStop(): String {
        val json = JSONObject().apply {
            put("type", "stop")
        }
        return json.toString() + "\n"
    }

    internal fun sanitizeField(raw: String, maxLength: Int): String {
        if (raw.isEmpty()) return ""
        val collapsed = buildString(raw.length.coerceAtMost(maxLength)) {
            var lastWasSpace = false
            for (ch in raw) {
                if (length >= maxLength) break
                when {
                    ch == '\n' || ch == '\r' || ch == '\t' -> {
                        if (!lastWasSpace && isNotEmpty()) {
                            append(' ')
                            lastWasSpace = true
                        }
                    }
                    ch.code < 0x20 || ch.code == 0x7F -> {
                        // Drop ASCII control characters so serial line framing stays clean
                    }
                    ch.isWhitespace() -> {
                        if (!lastWasSpace && isNotEmpty()) {
                            append(' ')
                            lastWasSpace = true
                        }
                    }
                    else -> {
                        append(ch)
                        lastWasSpace = false
                    }
                }
            }
        }
        return collapsed.trim()
    }
}
