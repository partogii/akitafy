package com.akita.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.akita.app.core.YouTubeLink
import com.akita.app.data.download.DownloadWorker
import com.akita.app.domain.repository.DownloadRepository
import com.akita.app.domain.repository.MusicRepository
import com.akita.app.playback.PlayerController
import com.akita.app.ui.AkitaApp
import com.akita.app.ui.AppViewModel
import com.akita.app.ui.theme.AkitaTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var playerController: PlayerController
    @Inject lateinit var musicRepository: MusicRepository
    @Inject lateinit var downloadRepository: DownloadRepository

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        playerController.connect()
        requestNotificationPermission()
        handleIntent(intent)

        setContent {
            val appViewModel: AppViewModel = hiltViewModel()
            val settings by appViewModel.settings.collectAsStateWithLifecycle()
            AkitaTheme(themeMode = settings.themeMode) {
                AkitaApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** A shared or opened YouTube link is resolved and played immediately. */
    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        intent.getStringExtra(DownloadWorker.EXTRA_RETRY_SONG_ID)?.let { songId ->
            intent.removeExtra(DownloadWorker.EXTRA_RETRY_SONG_ID)
            lifecycleScope.launch { downloadRepository.retry(songId) }
            return
        }
        if (intent.action != Intent.ACTION_VIEW && intent.action != Intent.ACTION_SEND) return
        val raw = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> intent.dataString
        }
        val videoId = YouTubeLink.parseVideoId(raw) ?: return
        lifecycleScope.launch {
            runCatching { musicRepository.getSong(videoId) }
                .onSuccess { song -> playerController.playSong(song) }
        }
    }
}
