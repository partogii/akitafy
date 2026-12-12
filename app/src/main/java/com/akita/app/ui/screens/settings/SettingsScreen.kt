package com.akita.app.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCell
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import com.akita.app.core.CoverStore
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.net.Uri
import java.io.File
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.akita.app.BuildConfig
import com.akita.app.domain.model.AppSettings
import com.akita.app.domain.model.AudioQuality
import com.akita.app.domain.model.ThemeMode
import com.akita.app.ui.components.SectionHeader
import com.akita.app.ui.player.PlayerViewModel

private val equalizerPresets = listOf(
    "Normal", "Classical", "Dance", "Flat", "Folk",
    "Heavy Metal", "Hip Hop", "Jazz", "Pop", "Rock",
)

private val sleepOptions = listOf(0, 10, 15, 30, 45, 60, 90)

@Composable
fun SettingsScreen(
    onOpenAbout: () -> Unit,
    onCheckForUpdates: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var showLastFmKeyDialog by remember { mutableStateOf(false) }
    var qualityTarget by remember { mutableStateOf<QualityTarget?>(null) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showReverbDialog by remember { mutableStateOf(false) }
    var showClearSearchHistoryDialog by remember { mutableStateOf(false) }
    var showEqualizerDialog by remember { mutableStateOf(false) }
    var profileName by remember { mutableStateOf(settings.displayName) }
    LaunchedEffect(settings.displayName) { profileName = settings.displayName }

    var pendingProfileUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val profilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) pendingProfileUri = uri
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val target = uri ?: return@rememberLauncherForActivityResult
        viewModel.exportBackup { payload ->
            runCatching {
                context.contentResolver.openOutputStream(target)?.use { stream ->
                    stream.write(payload.toByteArray())
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val target = uri ?: return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(target)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        if (text != null) viewModel.importBackup(text)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp),
            )
        }

        item { SectionHeader("Profile") }
        item {
            val profilePicturePath = settings.profilePicturePath
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable {
                            profilePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (!profilePicturePath.isNullOrBlank()) {
                        AsyncImage(
                            model = File(profilePicturePath),
                            contentDescription = "Profile picture",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(Icons.Rounded.Info, contentDescription = "Profile", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = profileName,
                        onValueChange = {
                            profileName = it
                            viewModel.setDisplayName(it)
                        },
                        label = { Text("Display name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tap avatar to change photo",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item { SectionHeader("Music source") }
        item {
            SettingRow(
                icon = Icons.Rounded.Key,
                title = "YouTube API key",
                subtitle = if (settings.hasApiKey) "Key saved on this device" else "Optional fallback search",
                onClick = { showApiKeyDialog = true },
            )
        }
        item {
            SwitchRow(
                title = "Use YouTube Data API for search",
                subtitle = "Fallback only. Each search costs 100 of 10,000 daily quota units.",
                checked = settings.useApiSearch && settings.hasApiKey,
                enabled = settings.hasApiKey,
                onCheckedChange = viewModel::setUseApiSearch,
            )
        }
        item {
            SettingRow(
                icon = Icons.Rounded.Key,
                title = "Last.fm API key",
                subtitle = if (settings.hasLastFmApiKey) {
                    "Used when related videos need a recommendation fallback"
                } else {
                    "Optional fallback for similar artists and tracks"
                },
                onClick = { showLastFmKeyDialog = true },
            )
        }

        item { SectionHeader("Playback") }
        item {
            SettingRow(
                icon = Icons.Rounded.NetworkCell,
                title = "Audio quality",
                subtitle = settings.audioQuality.label,
                onClick = { qualityTarget = QualityTarget.STREAM },
            )
        }
        item {
            SettingRow(
                icon = Icons.Rounded.Download,
                title = "Download quality",
                subtitle = "Highest available",
                onClick = {},
                enabled = false,
            )
        }
        item {
            SwitchRow(
                title = "Download over Wi-Fi only",
                subtitle = "Queue downloads when on mobile data",
                checked = settings.downloadOverWifiOnly,
                onCheckedChange = viewModel::setDownloadOverWifiOnly,
            )
        }
        item {
            SwitchRow(
                title = "Offline mode",
                subtitle = "Play downloaded songs only and skip network lookups",
                checked = settings.offlineMode,
                onCheckedChange = viewModel::setOfflineMode,
            )
        }

        item { SectionHeader("Playback extras") }
        item {
            SwitchRow(
                title = "Music Video",
                subtitle = "Show MV button on Now Playing",
                checked = settings.musicVideoEnabled,
                onCheckedChange = viewModel::setMusicVideoEnabled,
            )
        }
        item {
            SwitchRow(
                title = "Spotify Canvas",
                subtitle = "Looping Canvas behind album art on Now Playing",
                checked = settings.spotifyCanvasEnabled,
                onCheckedChange = viewModel::setSpotifyCanvasEnabled,
            )
        }
        item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text("Playback speed", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = String.format("%.2f×", settings.playbackSpeed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Slider(
                    value = settings.playbackSpeed.coerceIn(0.75f, 1.25f),
                    onValueChange = { viewModel.setPlaybackSpeed(it) },
                    valueRange = 0.75f..1.25f,
                    steps = ((1.25f - 0.75f) / 0.05f).toInt() - 1,
                )
                androidx.compose.material3.TextButton(onClick = { viewModel.setPlaybackSpeed(1f) }) {
                    Text("Reset to 1.00×")
                }
            }
        }
        item {
            SettingRow(
                icon = Icons.Rounded.Bedtime,
                title = "Sleep timer",
                subtitle = "Pause playback after a set time",
                onClick = { showSleepDialog = true },
            )
        }
        item {
            SwitchRow(
                title = "Equalizer",
                subtitle = "Android audio effect applied to playback",
                checked = settings.equalizerEnabled,
                onCheckedChange = viewModel::setEqualizerEnabled,
            )
        }
        item {
            SettingRow(
                icon = Icons.Rounded.Equalizer,
                title = "Equalizer preset",
                subtitle = if (settings.equalizerEnabled) settings.equalizerPreset else "Enable the equalizer first",
                onClick = { if (settings.equalizerEnabled) showEqualizerDialog = true },
            )
        }

        item {
            SettingRow(
                icon = Icons.Rounded.Info,
                title = "Reverb",
                subtitle = playerViewModel.state.collectAsStateWithLifecycle().value.reverbPreset,
                onClick = { showReverbDialog = true },
            )
        }
        item {
            Text(
                text = "Best experienced with headphones.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }

        item { SectionHeader("History") }
        item {
            SettingRow(
                icon = Icons.Rounded.History,
                title = "Clear search history",
                subtitle = "Remove recent search suggestions",
                onClick = { showClearSearchHistoryDialog = true },
            )
        }

        item { SectionHeader("Backup") }
        item {
            SettingRow(
                icon = Icons.Rounded.FileUpload,
                title = "Export library",
                subtitle = "Save playlists and liked songs as JSON",
                onClick = { exportLauncher.launch("akita-backup.json") },
            )
        }
        item {
            SettingRow(
                icon = Icons.Rounded.FileDownload,
                title = "Restore library",
                subtitle = "Merge an Akitafy JSON backup into this library",
                onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) },
            )
        }

        item { SectionHeader("Appearance") }
        item {
            SettingRow(
                icon = Icons.Rounded.Equalizer,
                title = "Theme",
                subtitle = settings.themeMode.label,
                onClick = { showThemeDialog = true },
            )
        }

        item { SectionHeader("Updates") }
        item {
            SwitchRow(
                title = "Check for updates automatically",
                subtitle = "Download new versions automatically; Android will ask before installing.",
                checked = settings.autoUpdateEnabled,
                onCheckedChange = viewModel::setAutoUpdateEnabled,
            )
        }
        item {
            val availableUpdate = updateState.available
            val updateError = updateState.error
            val updateMessage = updateState.message
            SettingRow(
                icon = Icons.Rounded.Download,
                title = "Check & install updates",
                subtitle = when {
                    updateState.isChecking -> "Checking GitHub releases…"
                    updateState.isDownloading -> "Downloading version ${availableUpdate?.version.orEmpty()}…"
                    availableUpdate != null -> "Version ${availableUpdate.version} is available"
                    updateError != null -> updateError
                    updateMessage != null -> updateMessage
                    else -> "Check, download, and install the latest Akitafy release"
                },
                onClick = onCheckForUpdates,
            )
        }

        item { SectionHeader("About") }
        item {
            SettingRow(
                icon = Icons.Rounded.Info,
                title = "About Akitafy",
                subtitle = "Version ${BuildConfig.VERSION_NAME} · legal notice",
                onClick = onOpenAbout,
            )
        }
        item {
            Text(
                text = "Akitafy is a personal project. Catalog and audio come from YouTube.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
            item { Spacer(Modifier.height(24.dp)) }
        }

        pendingProfileUri?.let { uri ->
            com.akita.app.ui.screens.crop.CropScreen(
                imageUri = uri,
                circular = true,
                onCropped = { path ->
                    viewModel.setProfilePicturePath(path)
                    pendingProfileUri = null
                },
                onCancel = { pendingProfileUri = null },
            )
        }
    }

    if (showApiKeyDialog) {
        ApiKeyDialog(
            title = "YouTube Data API key",
            description = "Stored privately on this device. Without a key, Akitafy uses NewPipeExtractor, " +
                "which needs no key at all.",
            currentKey = settings.apiKey,
            onDismiss = { showApiKeyDialog = false },
            onSave = {
                viewModel.setApiKey(it)
                showApiKeyDialog = false
            },
        )
    }
    if (showLastFmKeyDialog) {
        ApiKeyDialog(
            title = "Last.fm API key",
            description = "Stored privately on this device. It is used only when NewPipe related videos " +
                "do not provide enough recommendations.",
            currentKey = settings.lastFmApiKey,
            onDismiss = { showLastFmKeyDialog = false },
            onSave = {
                viewModel.setLastFmApiKey(it)
                showLastFmKeyDialog = false
            },
        )
    }

    qualityTarget?.let {
        ChoiceDialog(
            title = "Audio quality",
            options = AudioQuality.entries.map { it.name to "${it.label}: ${it.description}" },
            selected = settings.audioQuality.name,
            onDismiss = { qualityTarget = null },
            onSelect = { name ->
                val quality = AudioQuality.fromName(name)
                viewModel.setAudioQuality(quality)
                qualityTarget = null
            },
        )
    }

    if (showThemeDialog) {
        ChoiceDialog(
            title = "Theme",
            options = ThemeMode.entries.map { it.name to it.label },
            selected = settings.themeMode.name,
            onDismiss = { showThemeDialog = false },
            onSelect = {
                viewModel.setThemeMode(ThemeMode.entries.first { mode -> mode.name == it })
                showThemeDialog = false
            },
        )
    }

    if (showSleepDialog) {
        ChoiceDialog(
            title = "Sleep timer",
            options = sleepOptions.map { minutes ->
                minutes.toString() to if (minutes == 0) "Off" else "$minutes minutes"
            },
            selected = "0",
            onDismiss = { showSleepDialog = false },
            onSelect = { value ->
                playerViewModel.setSleepTimer(value.toIntOrNull() ?: 0)
                showSleepDialog = false
            },
        )
    }

    if (showReverbDialog) {
        ChoiceDialog(
            title = "Reverb",
            options = listOf("Off" to "Off", "Room" to "Room", "Hall" to "Hall"),
            selected = playerViewModel.state.collectAsStateWithLifecycle().value.reverbPreset,
            onDismiss = { showReverbDialog = false },
            onSelect = { preset ->
                playerViewModel.setReverbPreset(preset)
                showReverbDialog = false
            },
        )
    }

    if (showEqualizerDialog) {
        ChoiceDialog(
            title = "Equalizer preset",
            options = equalizerPresets.map { it to it },
            selected = settings.equalizerPreset,
            onDismiss = { showEqualizerDialog = false },
            onSelect = { preset ->
                viewModel.setEqualizerPreset(preset)
                showEqualizerDialog = false
            },
        )
    }

    if (showClearSearchHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearSearchHistoryDialog = false },
            title = { Text("Clear search history?") },
            text = { Text("This removes all saved search queries.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearSearchHistory()
                    showClearSearchHistoryDialog = false
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearSearchHistoryDialog = false }) { Text("Cancel") }
            },
        )
    }

    message?.let { text ->
        AlertDialog(
            onDismissRequest = viewModel::consumeMessage,
            title = { Text("Library backup") },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = viewModel::consumeMessage) { Text("OK") }
            },
        )
    }
}

private enum class QualityTarget { STREAM }

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (enabled) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun ApiKeyDialog(
    title: String,
    description: String,
    currentKey: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var key by remember { mutableStateOf(currentKey) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(key.trim()) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun ChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(value) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == selected, onClick = { onSelect(value) })
                        Spacer(Modifier.width(4.dp))
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
