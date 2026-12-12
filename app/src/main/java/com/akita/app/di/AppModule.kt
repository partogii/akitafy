package com.akita.app.di

import android.content.Context
import androidx.room.Room
import androidx.work.WorkManager
import com.akita.app.data.local.AkitaDatabase
import com.akita.app.data.local.DownloadDao
import com.akita.app.data.local.HistoryDao
import com.akita.app.data.local.LikedDao
import com.akita.app.data.local.DiscoveryDao
import com.akita.app.data.local.LyricsDao
import com.akita.app.data.local.MusicVideoCacheDao
import com.akita.app.data.local.PlaylistDao
import com.akita.app.data.local.QueueDao
import com.akita.app.data.local.SongDao
import com.akita.app.data.repository.GenreRepositoryImpl
import com.akita.app.data.repository.LibraryRepositoryImpl
import com.akita.app.data.repository.SettingsRepositoryImpl
import com.akita.app.domain.repository.GenreRepository
import com.akita.app.domain.repository.LibraryRepository
import com.akita.app.domain.repository.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AkitaDatabase =
        Room.databaseBuilder(context, AkitaDatabase::class.java, AkitaDatabase.NAME)
            .addMigrations(
                AkitaDatabase.MIGRATION_1_2,
                AkitaDatabase.MIGRATION_2_3,
                AkitaDatabase.MIGRATION_3_4,
                AkitaDatabase.MIGRATION_4_5,
                AkitaDatabase.MIGRATION_5_6,
                AkitaDatabase.MIGRATION_6_7,
                AkitaDatabase.MIGRATION_7_8,
            )
            .build()

    @Provides fun provideSongDao(db: AkitaDatabase): SongDao = db.songDao()
    @Provides fun provideLikedDao(db: AkitaDatabase): LikedDao = db.likedDao()
    @Provides fun providePlaylistDao(db: AkitaDatabase): PlaylistDao = db.playlistDao()
    @Provides fun provideHistoryDao(db: AkitaDatabase): HistoryDao = db.historyDao()
    @Provides fun provideDiscoveryDao(db: AkitaDatabase): DiscoveryDao = db.discoveryDao()
    @Provides fun provideLyricsDao(db: AkitaDatabase): LyricsDao = db.lyricsDao()
    @Provides fun provideDownloadDao(db: AkitaDatabase): DownloadDao = db.downloadDao()
    @Provides fun provideQueueDao(db: AkitaDatabase): QueueDao = db.queueDao()
    @Provides fun provideMusicVideoCacheDao(db: AkitaDatabase): MusicVideoCacheDao = db.musicVideoCacheDao()
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideOkHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Provides
    @Singleton
    fun provideGeniusClient(client: OkHttpClient): com.akita.app.data.remote.GeniusClient =
        com.akita.app.data.remote.GeniusClient(client)

    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager =
        WorkManager.getInstance(context)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindLibraryRepository(impl: LibraryRepositoryImpl): LibraryRepository

    @Binds
    @Singleton
    abstract fun bindGenreRepository(impl: GenreRepositoryImpl): GenreRepository

    @Binds
    @Singleton
    abstract fun bindMusicRepository(impl: com.akita.app.data.repository.MusicRepositoryImpl): com.akita.app.domain.repository.MusicRepository

    @Binds
    @Singleton
    abstract fun bindDownloadRepository(
        impl: com.akita.app.data.repository.DownloadRepositoryImpl,
    ): com.akita.app.domain.repository.DownloadRepository

    @Binds
    @Singleton
    abstract fun bindLyricsRepository(
        impl: com.akita.app.data.repository.LyricsRepositoryImpl,
    ): com.akita.app.domain.repository.LyricsRepository

    @Binds
    @Singleton
    abstract fun bindBackupRepository(
        impl: com.akita.app.data.repository.BackupRepositoryImpl,
    ): com.akita.app.domain.repository.BackupRepository
}
