package com.akita.app.data.local

import com.akita.app.data.local.entity.DownloadEntity
import com.akita.app.data.local.entity.DownloadWithSong
import com.akita.app.data.local.entity.LyricsEntity
import com.akita.app.data.local.entity.PlaylistEntity
import com.akita.app.data.local.entity.RecentWithSong
import com.akita.app.data.local.entity.SongEntity
import com.akita.app.domain.model.DownloadItem
import com.akita.app.domain.model.Lyrics
import com.akita.app.domain.model.Playlist
import com.akita.app.domain.model.Song
import com.akita.app.domain.util.LrcParser

fun Song.toEntity(): SongEntity = SongEntity(
    id = id,
    title = title,
    artist = artist,
    durationMs = durationMs,
    thumbnailUrl = thumbnailUrl,
    url = url,
    isLive = isLive,
)

fun SongEntity.toDomain(): Song = Song(
    id = id,
    title = title,
    artist = artist,
    durationMs = durationMs,
    thumbnailUrl = thumbnailUrl,
    url = url,
    isLive = isLive,
)

fun PlaylistRow.toDomain(): Playlist = Playlist(
    id = id,
    name = name,
    coverUri = coverUri,
    songCount = songCount,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun PlaylistEntity.toDomain(songCount: Int = 0): Playlist = Playlist(
    id = id,
    name = name,
    coverUri = coverUri,
    songCount = songCount,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun PlaylistSongRow.toDomain(): Song = Song(
    id = id,
    title = title,
    artist = artist,
    durationMs = durationMs,
    thumbnailUrl = thumbnailUrl,
    url = url,
    isLive = isLive,
)

fun DownloadEntity.toDomain(song: SongEntity?): DownloadItem = DownloadItem(
    songId = songId,
    song = song?.toDomain(),
    status = status,
    progress = progress,
    bytes = bytes,
    audioPath = audioPath,
    coverPath = coverPath,
    customCoverPath = customCoverPath,
    lyricsPath = lyricsPath,
    quality = quality,
    error = error,
    createdAt = createdAt,
    completedAt = completedAt,
)

fun DownloadWithSong.toDomain(): DownloadItem = download.toDomain(song)

fun RecentWithSong.toDomain(): Song? = song?.toDomain()

fun LyricsEntity.toDomain(): Lyrics {
    val lines = LrcParser.parse(syncedLrc)
    val translatedLines = LrcParser.parse(translatedLrc)
    val mergedLines = lines.mapIndexed { index, line ->
        val translation = translatedLines.getOrNull(index)
            ?.takeIf { it.timeMs == line.timeMs }
            ?.text
            ?.takeIf { it.isNotBlank() }
        line.copy(translation = translation)
    }
    return Lyrics(
        songId = songId,
        lines = mergedLines,
        plainText = plainText,
        instrumental = instrumental,
        offsetMs = offsetMs,
        matchedTitle = matchedTitle,
        matchedArtist = matchedArtist,
        source = source,
        translationLanguage = translationLanguage,
    )
}
