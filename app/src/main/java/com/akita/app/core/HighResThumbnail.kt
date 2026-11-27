package com.akita.app.core

import com.akita.app.domain.model.Song

object HighResThumbnail {
    fun url(song: Song): String {
        val id = song.id
        // Prefer YouTube's highest resolution thumbnail, fall back to the stored URL.
        if (id.isNotBlank()) {
            return "https://i.ytimg.com/vi/$id/maxresdefault.jpg"
        }
        return song.thumbnailUrl.orEmpty()
    }
}
