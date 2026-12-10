package com.oledmusicbridge.app

import com.oledmusicbridge.app.model.NowPlayingInfo
import com.oledmusicbridge.app.model.PlaybackState
import com.oledmusicbridge.app.protocol.ProtocolSerializer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolSerializerTest {

    @Test
    fun serializeTrack_escapesQuotesNewlinesAndPreservesUnicode() {
        val track = NowPlayingInfo(
            title = "Midnight \"Drive\"\nRemix",
            artist = "Ryūichi\tSakamoto",
            durationMs = 225_000L,
            positionMs = 84_000L,
            state = PlaybackState.PLAYING
        )

        val line = ProtocolSerializer.serializeTrack(track)
        assertTrue(line.endsWith("\n"))
        assertEquals(1, line.count { it == '\n' })

        val parsed = JSONObject(line.trimEnd('\n'))
        assertEquals("track", parsed.getString("type"))
        assertEquals("Midnight \"Drive\" Remix", parsed.getString("title"))
        assertEquals("Ryūichi Sakamoto", parsed.getString("artist"))
        assertEquals(225_000L, parsed.getLong("duration"))
        assertEquals(84_000L, parsed.getLong("position"))
        assertEquals("playing", parsed.getString("state"))
    }

    @Test
    fun serializeStopped_producesStopPacket() {
        val line = ProtocolSerializer.serializeTrack(
            NowPlayingInfo(state = PlaybackState.STOPPED)
        )
        val parsed = JSONObject(line.trimEnd('\n'))
        assertEquals("stop", parsed.getString("type"))
    }
}
