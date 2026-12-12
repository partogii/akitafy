package com.akita.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.compose.foundation.layout.padding
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.akita.app.core.YouTubeLink
import com.akita.app.data.download.DownloadWorker
import com.akita.app.data.update.AppUpdateManager
import com.akita.app.domain.repository.DownloadRepository
import com.akita.app.domain.repository.MusicRepository
import com.akita.app.domain.repository.SettingsRepository
import com.akita.app.playback.PlayerController
import com.akita.app.ui.AkitaApp
import com.akita.app.ui.AppViewModel
import com.akita.app.ui.theme.AkitaTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var playerController: PlayerController
    @Inject lateinit var musicRepository: MusicRepository
    @Inject lateinit var downloadRepository: DownloadRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var appUpdateManager: AppUpdateManager

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        playerController.connect()
        handleIntent(intent)

        setContent {
            val appViewModel: AppViewModel = hiltViewModel()
            val settings by appViewModel.settings.collectAsStateWithLifecycle()
            val updateState by appUpdateManager.state.collectAsStateWithLifecycle()
            val coroutineScope = rememberCoroutineScope()
            AkitaTheme(themeMode = settings.themeMode) {
                AkitaApp(
                    onCheckForUpdates = {
                        coroutineScope.launch {
                            appUpdateManager.checkAndInstallLatest(this@MainActivity, force = true)
                        }
                    },
                )
                updateState.available?.let { available ->
                    AlertDialog(
                        onDismissRequest = {
                            if (!updateState.isDownloading) appUpdateManager.dismissUpdate()
                        },
                        title = { Text("Akitafy update available") },
                        text = {
                            androidx.compose.foundation.layout.Column {
                                Text("Version ${available.version} is ready.")
                                if (available.notes.isNotBlank()) {
                                    Text(
                                        available.notes.take(MAX_UPDATE_NOTES_LENGTH),
                                        modifier = androidx.compose.ui.Modifier.padding(top = 8.dp),
                                    )
                                }
                                updateState.message?.let { Text(it) }
                                updateState.error?.let {
                                    Text(it, color = MaterialTheme.colorScheme.error)
                                }
                                if (updateState.isDownloading) {
                                    CircularProgressIndicator(
                                        modifier = androidx.compose.ui.Modifier.padding(top = 12.dp),
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(
                                enabled = !updateState.isDownloading,
                                onClick = {
                                    coroutineScope.launch {
                                        appUpdateManager.downloadAndInstall(this@MainActivity)
                                    }
                                },
                            ) {
                                Text(if (updateState.downloadedApk == null) "Download & install" else "Install update")
                            }
                        },
                        dismissButton = {
                            TextButton(
                                enabled = !updateState.isDownloading,
                                onClick = appUpdateManager::dismissUpdate,
                            ) { Text("Later") }
                        },
                    )
                }
            }
        }
        window.decorView.post { requestNotificationPermission() }
        lifecycleScope.launch {
            if (settingsRepository.settings.first().autoUpdateEnabled) {
                appUpdateManager.checkAndInstallLatest(this@MainActivity)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        appUpdateManager.resumeInstallIfPermitted(this)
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

    private companion object {
        const val MAX_UPDATE_NOTES_LENGTH = 1_000
    }
}
