package com.akita.app.playback

import com.akita.app.core.AkitaException
import com.akita.app.domain.repository.MusicRepository
import com.akita.app.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the audio-URL lifecycle: fresh extraction, short-lived caching (YouTube URLs expire),
 * proactive prefetch of the next track, and invalidation when a URL starts returning 403.
 */
@Singleton
class StreamUrlProvider @Inject constructor(
    private val musicRepository: MusicRepository,
    private val settingsRepository: SettingsRepository,
) {
    private data class CachedStream(val url: String, val fetchedAt: Long)

    private val cache = ConcurrentHashMap<String, CachedStream>()
    private val extractionMutex = Mutex()

    suspend fun resolve(videoId: String): String {
        if (videoId.isBlank()) throw AkitaException.NotFound("Song")
        val settings = settingsRepository.settings.first()
        val cached = cache[videoId]
        val now = System.currentTimeMillis()
        if (cached != null && now - cached.fetchedAt < CACHE_TTL_MS) {
            return cached.url
        }
        if (settings.offlineMode && cached == null) {
            throw AkitaException.Unavailable(
                "Offline mode is on and this song is not downloaded.",
            )
        }
        return extractionMutex.withLock {
            val fresh = cache[videoId]
            if (fresh != null && System.currentTimeMillis() - fresh.fetchedAt < CACHE_TTL_MS) {
                return@withLock fresh.url
            }
            val stream = withContext(Dispatchers.IO) {
                musicRepository.resolveStream(videoId, settings.audioQuality)
            }
            cache[videoId] = CachedStream(stream.url, System.currentTimeMillis())
            stream.url
        }
    }

    /** Called from ExoPlayer's loading thread by the ResolvingDataSource. */
    fun resolveBlocking(videoId: String): String = runBlocking { resolve(videoId) }

    suspend fun prefetch(videoId: String?) {
        if (videoId.isNullOrBlank()) return
        val cached = cache[videoId]
        if (cached != null && System.currentTimeMillis() - cached.fetchedAt < CACHE_TTL_MS) return
        runCatching { resolve(videoId) }
    }

    fun invalidate(videoId: String) {
        cache.remove(videoId)
    }

    fun clear() = cache.clear()

    companion object {
        /** YouTube googlevideo URLs usually live for hours; 30 minutes is a safe middle ground. */
        private const val CACHE_TTL_MS = 30 * 60 * 1000L
    }
}
