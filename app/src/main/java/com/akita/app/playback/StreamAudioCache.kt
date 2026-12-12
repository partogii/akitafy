package com.akita.app.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.akita.app.domain.model.AudioQuality
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import javax.inject.Inject
import javax.inject.Singleton
import java.io.File

@OptIn(UnstableApi::class)
@Singleton
class StreamAudioCache @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val cache by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SimpleCache(
            File(context.cacheDir, CACHE_DIRECTORY),
            LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
            StandaloneDatabaseProvider(context),
        )
    }

    fun dataSourceFactory(upstream: DataSource.Factory): CacheDataSource.Factory =
        CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    suspend fun prefetch(videoId: String, quality: AudioQuality, url: String) {
        runInterruptible(Dispatchers.IO) {
            val key = cacheKey(videoId, quality)
            if (cache.isCached(key, 0L, PREFETCH_BYTES)) return@runInterruptible

            val dataSpec = DataSpec.Builder()
                .setUri(Uri.parse(url))
                .setKey(key)
                .setLength(PREFETCH_BYTES)
                .build()
            val source = dataSourceFactory(DefaultDataSource.Factory(context)).createDataSource()
            CacheWriter(source, dataSpec, null, null).cache()
        }
    }

    fun cacheKey(videoId: String, quality: AudioQuality): String =
        "akita-audio-${quality.name}-$videoId"

    private companion object {
        const val CACHE_DIRECTORY = "stream-audio"
        const val MAX_CACHE_BYTES = 64L * 1024L * 1024L
        const val PREFETCH_BYTES = 2L * 1024L * 1024L
    }
}
