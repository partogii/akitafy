package com.akita.app.data.local

import androidx.room.Database
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.akita.app.data.local.entity.DownloadEntity
import com.akita.app.data.local.entity.GenreRecommendationEntity
import com.akita.app.data.local.entity.LikedSongEntity
import com.akita.app.data.local.entity.LyricsEntity
import com.akita.app.data.local.entity.MusicVideoCacheEntity
import com.akita.app.data.local.entity.PlayEventEntity
import com.akita.app.data.local.entity.PlayHistoryEntity
import com.akita.app.data.local.entity.UserBehaviorEntity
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
        PlayEventEntity::class,
        GenreRecommendationEntity::class,
        PlayHistoryEntity::class,
        UserBehaviorEntity::class,
        MusicVideoCacheEntity::class,
    ],
    version = 8,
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
    abstract fun discoveryDao(): DiscoveryDao
    abstract fun musicVideoCacheDao(): MusicVideoCacheDao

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

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS play_history (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, songId TEXT NOT NULL, playedAt INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_play_history_songId ON play_history (songId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_play_history_playedAt ON play_history (playedAt)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS search_history_new (" +
                        "query TEXT NOT NULL, timestamp INTEGER NOT NULL, PRIMARY KEY(query))"
                )
                db.execSQL("INSERT OR REPLACE INTO search_history_new (query, timestamp) SELECT query, searchedAt FROM search_history")
                db.execSQL("DROP TABLE search_history")
                db.execSQL("ALTER TABLE search_history_new RENAME TO search_history")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS play_events (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, songId TEXT NOT NULL, playedAt INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_play_events_songId ON play_events (songId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_play_events_playedAt ON play_events (playedAt)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS genre_recommendations (" +
                        "genre TEXT NOT NULL, position INTEGER NOT NULL, songsJson TEXT NOT NULL, " +
                        "playCount INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(genre))"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS user_behavior (" +
                        "songId TEXT NOT NULL PRIMARY KEY, playCount INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS music_video_cache (" +
                        "songId TEXT NOT NULL PRIMARY KEY, videoId TEXT)"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE music_video_cache ADD COLUMN version INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE search_history ADD COLUMN type TEXT NOT NULL DEFAULT 'QUERY'"
                )
                db.execSQL(
                    "ALTER TABLE search_history ADD COLUMN title TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL("ALTER TABLE search_history ADD COLUMN subtitle TEXT")
                db.execSQL("ALTER TABLE search_history ADD COLUMN thumbnailUrl TEXT")
                db.execSQL("ALTER TABLE search_history ADD COLUMN targetUrl TEXT")
                db.execSQL("ALTER TABLE search_history ADD COLUMN videoId TEXT")
                db.execSQL("ALTER TABLE search_history ADD COLUMN durationMs INTEGER")
            }
        }
    }
}
