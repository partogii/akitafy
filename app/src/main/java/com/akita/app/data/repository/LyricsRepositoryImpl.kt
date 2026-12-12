package com.akita.app.data.repository

import com.akita.app.core.AkitaException
import com.akita.app.data.local.LyricsDao
import com.akita.app.data.local.SongDao
import com.akita.app.data.local.entity.LyricsEntity
import com.akita.app.data.local.toDomain
import com.akita.app.data.local.toEntity
import com.akita.app.data.remote.LrclibClient
import com.akita.app.data.remote.MyMemoryTranslationClient
import com.akita.app.data.remote.AzLyricsClient
import com.akita.app.data.remote.GeniusClient
import com.akita.app.domain.model.LyricLine
import com.akita.app.domain.model.Lyrics
import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.LyricsRepository
import com.akita.app.domain.util.LrcParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

@Singleton
class LyricsRepositoryImpl @Inject constructor(
    private val lyricsDao: LyricsDao,
    private val songDao: SongDao,
    private val lrclibClient: LrclibClient,
    private val client: OkHttpClient,
    private val settingsRepository: com.akita.app.domain.repository.SettingsRepository,
    private val translationClient: MyMemoryTranslationClient,
) : LyricsRepository {
    private val geniusClient = GeniusClient(client)
    private val azLyricsClient = AzLyricsClient(client)

    override fun observeLyrics(songId: String): Flow<Lyrics?> =
        lyricsDao.observe(songId).map { entity ->
            entity?.toDomain()?.copy(songId = songId)
        }

    override suspend fun getLyrics(
        song: Song,
        forceRefresh: Boolean,
        includeTranslation: Boolean,
    ): Lyrics =
        withContext(Dispatchers.IO) {
            songDao.upsert(song.toEntity())
            var cached = lyricsDao.get(song.id)
            if (cached != null && cached.toDomain().hasAnyLyrics &&
                !LyricsCandidateSelector.matches(song, cached.matchedTitle, cached.matchedArtist)
            ) {
                lyricsDao.delete(song.id)
                cached = null
            }
            val targetLanguage = Locale.getDefault().toLanguageTag().ifBlank { "en" }
            val cachedLyrics = cached?.toDomain()?.copy(songId = song.id)
            if (!forceRefresh && cached != null && cachedLyrics?.hasAnyLyrics == true) {
                if (!includeTranslation ||
                    cached.translationLanguage == targetLanguage ||
                    cached.syncedLrc == null
                ) {
                    return@withContext cachedLyrics
                }
                val translated = translateLyrics(cachedLyrics, targetLanguage)
                val updated = cached.copy(
                    translatedLrc = translated.lines.toTranslationLrc(),
                    translationLanguage = targetLanguage,
                )
                lyricsDao.upsert(updated)
                return@withContext updated.toDomain().copy(songId = song.id)
            }

            val fetched = try {
                lrclibClient.findLyrics(song).copy(source = "LRCLIB")
            } catch (notFound: AkitaException.NotFound) {
                val apiKey = settingsRepository.settings.first().geniusApiKey
                val genius = if (apiKey.isNotBlank()) {
                    try {
                        geniusClient.findLyrics(song, apiKey)
                            .copy(source = "Genius")
                            .takeIf { lyrics ->
                                LyricsCandidateSelector.matches(song, lyrics.matchedTitle, lyrics.matchedArtist) &&
                                    LyricsCandidateSelector.hasUsableLyrics(lyrics.plainText)
                            }
                            ?.let { lyrics ->
                                lyrics.copy(plainText = LyricsCandidateSelector.cleanLyrics(lyrics.plainText))
                            }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                } else {
                    null
                }
                val azLyrics = try {
                    azLyricsClient.findLyrics(song)
                        .copy(source = "AZLyrics")
                        .takeIf { lyrics ->
                            LyricsCandidateSelector.matches(song, lyrics.matchedTitle, lyrics.matchedArtist) &&
                                LyricsCandidateSelector.hasUsableLyrics(lyrics.plainText)
                        }
                        ?.let { lyrics ->
                            lyrics.copy(plainText = LyricsCandidateSelector.cleanLyrics(lyrics.plainText))
                        }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                genius ?: azLyrics ?: Lyrics.unavailable(song.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                cached?.let { return@withContext it.toDomain().copy(songId = song.id) }
                throw error
            }

            val rawEntity = LyricsEntity(
                songId = song.id,
                syncedLrc = if (fetched.lines.isEmpty()) null else LrcParser.format(fetched.lines),
                translatedLrc = null,
                translationLanguage = null,
                plainText = fetched.plainText,
                instrumental = fetched.instrumental,
                offsetMs = cached?.offsetMs ?: 0L,
                matchedTitle = fetched.matchedTitle,
                matchedArtist = fetched.matchedArtist,
                source = fetched.source,
                fetchedAt = System.currentTimeMillis(),
            )
            lyricsDao.upsert(rawEntity)
            if (!includeTranslation || fetched.lines.isEmpty()) {
                return@withContext rawEntity.toDomain().copy(songId = song.id)
            }

            val translated = translateLyrics(fetched, targetLanguage)
            val translatedEntity = rawEntity.copy(
                syncedLrc = if (translated.lines.isEmpty()) null else LrcParser.format(translated.lines),
                translatedLrc = translated.lines.toTranslationLrc(),
                translationLanguage = targetLanguage.takeIf { translated.lines.isNotEmpty() },
                plainText = translated.plainText,
                matchedTitle = translated.matchedTitle,
                matchedArtist = translated.matchedArtist,
                source = translated.source,
            )
            lyricsDao.upsert(translatedEntity)
            translatedEntity.toDomain().copy(songId = song.id)
        }

    override suspend fun setOffset(songId: String, offsetMs: Long) = withContext(Dispatchers.IO) {
        lyricsDao.updateOffset(songId, offsetMs.coerceIn(-30_000L, 30_000L))
    }

    override suspend fun clear(songId: String) = withContext(Dispatchers.IO) {
        lyricsDao.delete(songId)
    }

    private suspend fun translateLyrics(lyrics: Lyrics, targetLanguage: String): Lyrics {
        if (lyrics.lines.isEmpty()) return lyrics.copy(translationLanguage = targetLanguage)
        val texts = lyrics.lines
            .map { it.text.trim() }
            .filter { it.isNotBlank() && it != "♪" }
            .distinct()
        val semaphore = Semaphore(MAX_CONCURRENT_TRANSLATIONS)
        val translations = coroutineScope {
            texts.map { text ->
                async {
                    text to semaphore.withPermit {
                        try {
                            translationClient.translate(text, targetLanguage)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
            }.awaitAll().toMap()
        }
        return lyrics.copy(
            lines = lyrics.lines.map { line -> line.copy(translation = translations[line.text.trim()]) },
            translationLanguage = targetLanguage,
        )
    }

    private fun List<LyricLine>.toTranslationLrc(): String? {
        if (none { !it.translation.isNullOrBlank() }) return null
        return LrcParser.format(map { line -> line.copy(text = line.translation.orEmpty()) })
    }

    private companion object {
        const val MAX_CONCURRENT_TRANSLATIONS = 4
    }
}
