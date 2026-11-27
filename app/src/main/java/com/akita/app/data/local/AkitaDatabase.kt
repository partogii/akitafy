package com.akita.app.data.local

import androidx.room.Database
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.akita.app.data.local.entity.DownloadEntity
import com.akita.app.data.local.entity.LikedSongEntity
import com.akita.app.data.local.entity.LyricsEntity
import com.akita.app.data.local.entity.PlaylistEntity
import com.akita.app.data.local.entity.PlaylistItemEntity
import com.akita.app.data.local.entity.QueueItemEntity
import com.akita.app.data.local.entity.QueueStateEntity
import com.akita.app.data.local.entity.RecentPlayEntity
import com.akita.app.data.local.entity.SearchHistoryEntity
import com.akita.app.data.local.entity.SongEntity

@Database(
    entities = [
        SongEntity::class,
        LikedSongEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        RecentPlayEntity::class,
        SearchHistoryEntity::class,
        DownloadEntity::class,
        LyricsEntity::class,
        QueueStateEntity::class,
        QueueItemEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AkitaDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun likedDao(): LikedDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun historyDao(): HistoryDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun downloadDao(): DownloadDao
    abstract fun queueDao(): QueueDao

    companion object {
        const val NAME = "akita.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE lyrics ADD COLUMN translatedLrc TEXT")
                db.execSQL("ALTER TABLE lyrics ADD COLUMN translationLanguage TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE lyrics ADD COLUMN source TEXT")
            }
        }
    }
}
