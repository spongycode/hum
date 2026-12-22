package com.spongycode.hum

import com.spongycode.hum.data.BoundedLruCache
import com.spongycode.hum.data.Track
import com.spongycode.hum.data.WatchMusicRepository
import com.spongycode.hum.playback.PlaybackActions
import com.spongycode.hum.playback.PlayerBridge
import com.spongycode.hum.ui.components.formatTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HumUnitTests {

    @Test
    fun boundedLruCache_evictsLeastRecentlyUsed() {
        val cache = BoundedLruCache<String, Int>(2)
        cache.put("a", 1)
        cache.put("b", 2)
        // Touch "a" so "b" becomes least recently used.
        assertEquals(1, cache.get("a"))
        cache.put("c", 3)

        assertEquals(1, cache.get("a"))
        assertNull(cache.get("b"))
        assertEquals(3, cache.get("c"))
    }

    @Test
    fun boundedLruCache_removeDeletesEntry() {
        val cache = BoundedLruCache<String, String>(2)
        cache.put("k", "v")
        cache.remove("k")
        assertNull(cache.get("k"))
    }

    @Test
    fun extractVideoId_handlesWatchAndShortUrls() {
        assertEquals(
            "dQw4w9WgXcQ",
            WatchMusicRepository.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=RD"),
        )
        assertEquals(
            "abc123",
            WatchMusicRepository.extractVideoId("https://youtu.be/abc123?si=xyz"),
        )
        assertNull(WatchMusicRepository.extractVideoId("https://example.com/no-video"))
        assertNull(WatchMusicRepository.extractVideoId("   "))
        assertNull(WatchMusicRepository.extractVideoId(null))
    }

    @Test
    fun parseStreamExpiryMs_respectsExpireParamAndCap() {
        val nowMs = 1_700_000_000_000L
        val thirtyMinLater = nowMs + 30 * 60 * 1000L

        // Expire 10 minutes from now -> 10m minus 60s buffer.
        val tenMinSec = (nowMs / 1000L) + 600L
        assertEquals(
            tenMinSec * 1000L - 60_000L,
            WatchMusicRepository.parseStreamExpiryMs("https://example.com/audio?expire=$tenMinSec", nowMs),
        )

        // Expire 6 hours from now -> capped at 30 minutes.
        val sixHoursSec = (nowMs / 1000L) + 21_600L
        assertEquals(
            thirtyMinLater,
            WatchMusicRepository.parseStreamExpiryMs("https://example.com/audio?expire=$sixHoursSec", nowMs),
        )

        // Missing expire -> fallback 30 minutes.
        assertEquals(
            thirtyMinLater,
            WatchMusicRepository.parseStreamExpiryMs("https://example.com/audio", nowMs),
        )
    }

    @Test
    fun formatTime_formatsMinutesAndSeconds() {
        assertEquals("0:00", formatTime(0L))
        assertEquals("0:00", formatTime(-5_000L))
        assertEquals("0:05", formatTime(5_000L))
        assertEquals("1:09", formatTime(69_999L))
        assertEquals("12:34", formatTime(754_000L))
    }

    @Test
    fun playerBridge_queuesActionUntilAttached() {
        val calls = mutableListOf<String>()
        val fakeActions = object : PlaybackActions {
            override fun playQueue(tracks: List<Track>, startIndex: Int) {
                calls.add("play:${tracks[startIndex].videoId}:$startIndex")
            }
            override fun togglePlayPause() { calls.add("toggle") }
            override fun skipNext() { calls.add("next") }
            override fun skipPrev() { calls.add("prev") }
            override fun seekTo(positionMs: Long) { calls.add("seek:$positionMs") }
            override fun seekBy(deltaMs: Long) { calls.add("seekBy:$deltaMs") }
        }

        // Ensure clean detached state before queuing.
        PlayerBridge.detach(fakeActions)
        val track = Track("vid1", "Song", "Artist", 180_000L, "https://example.com/t.jpg")
        PlayerBridge.playQueue(listOf(track), 0)
        assertEquals(emptyList<String>(), calls)

        PlayerBridge.attach(fakeActions)
        assertEquals(listOf("play:vid1:0"), calls)

        PlayerBridge.detach(fakeActions)
    }
}
