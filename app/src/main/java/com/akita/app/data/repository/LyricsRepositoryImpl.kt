package com.akita.app.data.repository

import com.akita.app.core.AkitaException
import com.akita.app.data.local.LyricsDao
import com.akita.app.data.local.SongDao
import com.akita.app.data.local.entity.LyricsEntity
import com.akita.app.data.local.toDomain
import com.akita.app.data.local.toEntity
import com.akita.app.data.remote.LrclibClient
import com.akita.app.data.remote.MyMemoryTranslationClient
import com.akita.app.domain.model.LyricLine
import com.akita.app.domain.model.Lyrics
import com.akita.app.domain.model.Song
import com.akita.app.domain.repository.LyricsRepository
import com.akita.app.domain.util.LrcParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.Locale
import com.akita.app.data.remote.GeniusClient
import com.akita.app.data.remote.AzLyricsClient
import okhttp3.OkHttpClient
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

    override suspend fun getLyrics(song: Song, forceRefresh: Boolean): Lyrics =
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
            if (!forceRefresh && cached != null && cached.translationLanguage == targetLanguage) {
                return@withContext cached.toDomain().copy(songId = song.id)
            }
            if (!forceRefresh && cached != null && cached.syncedLrc != null) {
                val translated = translateLyrics(cached.toDomain().copy(songId = song.id), targetLanguage)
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
                    runCatching { geniusClient.findLyrics(song, apiKey).copy(source = "Genius") }
                        .getOrNull()
                        ?.takeIf { lyrics ->
                            LyricsCandidateSelector.matches(song, lyrics.matchedTitle, lyrics.matchedArtist) &&
                                LyricsCandidateSelector.hasUsableLyrics(lyrics.plainText)
                        }
                        ?.let { lyrics ->
                            lyrics.copy(plainText = LyricsCandidateSelector.cleanLyrics(lyrics.plainText))
                        }
                } else null
                genius ?: runCatching { azLyricsClient.findLyrics(song).copy(source = "AZLyrics") }
                    .getOrNull()
                    ?.takeIf { lyrics ->
                        LyricsCandidateSelector.matches(song, lyrics.matchedTitle, lyrics.matchedArtist) &&
                            LyricsCandidateSelector.hasUsableLyrics(lyrics.plainText)
                    }
                    ?.let { lyrics ->
                        lyrics.copy(plainText = LyricsCandidateSelector.cleanLyrics(lyrics.plainText))
                    }
                    ?: Lyrics.unavailable(song.id)
            } catch (error: Throwable) {
                cached?.let { return@withContext it.toDomain().copy(songId = song.id) }
                throw error
            }

            val translated = translateLyrics(fetched, targetLanguage)
            val entity = LyricsEntity(
                songId = song.id,
                syncedLrc = if (translated.lines.isEmpty()) null else LrcParser.format(translated.lines),
                translatedLrc = translated.lines.toTranslationLrc(),
                translationLanguage = targetLanguage.takeIf { translated.lines.isNotEmpty() },
                plainText = translated.plainText,
                instrumental = translated.instrumental,
                offsetMs = cached?.offsetMs ?: 0L,
                matchedTitle = translated.matchedTitle,
                matchedArtist = translated.matchedArtist,
                source = translated.source,
                fetchedAt = System.currentTimeMillis(),
            )
            lyricsDao.upsert(entity)
            entity.toDomain().copy(songId = song.id)
        }

    override suspend fun setOffset(songId: String, offsetMs: Long) = withContext(Dispatchers.IO) {
        lyricsDao.updateOffset(songId, offsetMs.coerceIn(-30_000L, 30_000L))
    }

    override suspend fun clear(songId: String) = withContext(Dispatchers.IO) {
        lyricsDao.delete(songId)
    }

    private suspend fun translateLyrics(lyrics: Lyrics, targetLanguage: String): Lyrics {
        if (lyrics.lines.isEmpty()) return lyrics.copy(translationLanguage = targetLanguage)
        val translations = lyrics.lines
            .map { it.text.trim() }
            .filter { it.isNotBlank() && it != "♪" }
            .distinct()
            .associateWith { text -> runCatching { translationClient.translate(text, targetLanguage) }.getOrNull() }
        return lyrics.copy(
            lines = lyrics.lines.map { line -> line.copy(translation = translations[line.text.trim()]) },
            translationLanguage = targetLanguage,
        )
    }

    private fun List<LyricLine>.toTranslationLrc(): String? {
        if (none { !it.translation.isNullOrBlank() }) return null
        return LrcParser.format(map { line -> line.copy(text = line.translation.orEmpty()) })
    }
}
