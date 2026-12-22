package com.spongycode.hum.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.net.URI
import java.util.Locale

data class Track(
    val videoId: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val thumbnailUrl: String,
)

private data class ResolvedStream(
    val streamUrl: String,
    val expiresAtMs: Long,
)

internal class BoundedLruCache<K, V>(private val maxEntries: Int) {
    private val map = object : LinkedHashMap<K, V>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun get(key: K): V? = map[key]

    @Synchronized
    fun put(key: K, value: V) {
        map[key] = value
    }

    @Synchronized
    fun remove(key: K) {
        map.remove(key)
    }
}

object WatchMusicRepository {

    private val PREFERRED_ITAGS = listOf(140, 251, 250, 139, 249)
    private val TOPIC_SUFFIX_REGEX = Regex("\\s*-\\s*Topic$", RegexOption.IGNORE_CASE)
    private const val STREAM_CACHE_TTL_MS = 30 * 60 * 1000L
    private const val STREAM_EXPIRY_BUFFER_MS = 60 * 1000L
    private const val MAX_STREAM_CACHE_ENTRIES = 40
    private const val MAX_SUGGESTIONS_CACHE_ENTRIES = 30
    private const val SUGGESTION_MIN_DURATION_SEC = 35L
    private const val SUGGESTION_MAX_DURATION_SEC = 900L

    private val streamCache = BoundedLruCache<String, ResolvedStream>(MAX_STREAM_CACHE_ENTRIES)
    private val suggestionsCache = BoundedLruCache<String, List<Track>>(MAX_SUGGESTIONS_CACHE_ENTRIES)

    @Volatile
    private var initialized = false

    fun init() {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                val localization = runCatching {
                    Localization.fromLocale(Locale.getDefault())
                }.getOrDefault(Localization.DEFAULT)
                NewPipe.init(OkHttpDownloader.instance, localization)
                initialized = true
            }
        }
    }

    suspend fun searchSongs(query: String): List<Track> = withContext(Dispatchers.IO) {
        init()
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()

        val youtube = ServiceList.YouTube
        val musicSongs = runCatching {
            val handler = youtube.searchQHFactory.fromQuery(
                trimmed,
                listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
                "",
            )
            mapStreamItems(SearchInfo.getInfo(youtube, handler).relatedItems)
        }.getOrDefault(emptyList())

        if (musicSongs.isNotEmpty()) return@withContext musicSongs

        val fallbackHandler = youtube.searchQHFactory.fromQuery(trimmed)
        mapStreamItems(SearchInfo.getInfo(youtube, fallbackHandler).relatedItems)
    }

    suspend fun resolveAudioStream(videoId: String): String = withContext(Dispatchers.IO) {
        init()
        val now = System.currentTimeMillis()
        streamCache.get(videoId)?.let { cached ->
            if (now < cached.expiresAtMs) return@withContext cached.streamUrl
        }

        val info = StreamInfo.getInfo("https://www.youtube.com/watch?v=$videoId")
        val selected = selectBestProgressiveAudio(info.audioStreams)
            ?: throw IllegalStateException("No playable audio stream for $videoId")

        streamCache.put(
            videoId,
            ResolvedStream(
                streamUrl = selected.content,
                expiresAtMs = parseStreamExpiryMs(selected.content, now),
            ),
        )
        selected.content
    }

    suspend fun fetchSuggestions(
        seedVideoId: String,
        excludeVideoIds: Set<String> = emptySet(),
    ): List<Track> = withContext(Dispatchers.IO) {
        val cleanSeed = seedVideoId.trim()
        if (cleanSeed.isEmpty()) return@withContext emptyList()
        init()

        suggestionsCache.get(cleanSeed)?.let { cached ->
            return@withContext cached.filterNot { it.videoId == cleanSeed || it.videoId in excludeVideoIds }
        }

        val mixUrls = listOf(
            "https://www.youtube.com/watch?v=$cleanSeed&list=RDAMVM$cleanSeed",
            "https://www.youtube.com/watch?v=$cleanSeed&list=RD$cleanSeed",
        )
        for (mixUrl in mixUrls) {
            val mixTracks = runCatching {
                val mixInfo = PlaylistInfo.getInfo(ServiceList.YouTube, mixUrl)
                mapSuggestionItems(mixInfo.relatedItems, cleanSeed)
            }.getOrDefault(emptyList())
            if (mixTracks.size >= 3) {
                suggestionsCache.put(cleanSeed, mixTracks)
                return@withContext mixTracks.filterNot { it.videoId in excludeVideoIds }
            }
        }

        val related = runCatching {
            val info = StreamInfo.getInfo("https://www.youtube.com/watch?v=$cleanSeed")
            mapSuggestionItems(info.relatedItems, cleanSeed)
        }.getOrDefault(emptyList())
        if (related.isNotEmpty()) {
            suggestionsCache.put(cleanSeed, related)
        }
        related.filterNot { it.videoId in excludeVideoIds }
    }

    fun invalidate(videoId: String) {
        streamCache.remove(videoId)
    }

    private fun mapStreamItems(items: List<*>): List<Track> =
        items.filterIsInstance<StreamInfoItem>()
            .filter { it.duration > 0 }
            .take(15)
            .mapNotNull(::toTrack)

    private fun mapSuggestionItems(items: List<*>, seedVideoId: String): List<Track> {
        val seen = HashSet<String>().apply { add(seedVideoId) }
        return items.filterIsInstance<StreamInfoItem>()
            .filter { it.duration in SUGGESTION_MIN_DURATION_SEC..SUGGESTION_MAX_DURATION_SEC }
            .mapNotNull(::toTrack)
            .filter { seen.add(it.videoId) }
            .take(15)
    }

    private fun toTrack(item: StreamInfoItem): Track? {
        val videoId = extractVideoId(item.url) ?: return null
        val artist = item.uploaderName
            ?.replace(TOPIC_SUFFIX_REGEX, "")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "YouTube Music"
        return Track(
            videoId = videoId,
            title = item.name?.takeIf { it.isNotBlank() } ?: "Untitled",
            artist = artist,
            durationMs = item.duration * 1000L,
            thumbnailUrl = item.thumbnails.lastOrNull()?.url
                ?: "https://i.ytimg.com/vi/$videoId/mqdefault.jpg",
        )
    }

    internal fun selectBestProgressiveAudio(streams: List<AudioStream>): AudioStream? {
        val progressive = streams.filter {
            it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.content.startsWith("http")
        }
        if (progressive.isEmpty()) return null
        for (targetItag in PREFERRED_ITAGS) {
            progressive.firstOrNull { it.itagItem?.id == targetItag }?.let { return it }
        }
        return progressive.maxByOrNull { it.averageBitrate }
    }

    internal fun parseStreamExpiryMs(url: String, nowMs: Long): Long {
        val fallback = nowMs + STREAM_CACHE_TTL_MS
        val rawExpire = extractQueryParam(url, "expire")?.toLongOrNull() ?: return fallback
        val expireMs = rawExpire * 1000L - STREAM_EXPIRY_BUFFER_MS
        return expireMs.coerceAtMost(fallback)
    }

    internal fun extractVideoId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        extractQueryParam(url, "v")?.let { return it }
        val host = uri.host.orEmpty()
        val segments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
        return if (host.contains("youtu.be") && segments.isNotEmpty()) segments.last() else null
    }

    private fun extractQueryParam(url: String, name: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        val query = uri.rawQuery ?: return null
        for (pair in query.split('&')) {
            val eqIdx = pair.indexOf('=')
            if (eqIdx > 0 && pair.substring(0, eqIdx) == name) {
                val value = pair.substring(eqIdx + 1).trim()
                if (value.isNotEmpty()) return value
            }
        }
        return null
    }
}
