package com.akita.app.data.local.entity

import androidx.room.Embedded
import androidx.room.Relation

data class RecentWithSong(
    @Embedded val recent: RecentPlayEntity,
    @Relation(parentColumn = "songId", entityColumn = "id")
    val song: SongEntity?,
)
