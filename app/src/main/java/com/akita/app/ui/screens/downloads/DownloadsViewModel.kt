package com.akita.app.ui.screens.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akita.app.domain.model.DownloadItem
import com.akita.app.domain.repository.DownloadRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val downloadRepository: DownloadRepository,
) : ViewModel() {

    val downloads = downloadRepository.observeDownloads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totalBytes = downloadRepository.observeTotalBytes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    fun pause(songId: String) {
        viewModelScope.launch { downloadRepository.pause(songId) }
    }

    fun resume(songId: String) {
        viewModelScope.launch { downloadRepository.resume(songId) }
    }

    fun retry(songId: String) {
        viewModelScope.launch { downloadRepository.retry(songId) }
    }

    fun cancel(songId: String) {
        viewModelScope.launch { downloadRepository.cancel(songId) }
    }

    fun remove(songId: String) {
        viewModelScope.launch { downloadRepository.remove(songId) }
    }

    fun setCustomCover(songId: String, uri: String?) {
        viewModelScope.launch { downloadRepository.setCustomCover(songId, uri) }
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 MB"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    bytes < 1024L * 1024 * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}

val DownloadItem.percentLabel: String
    get() = when (status) {
        com.akita.app.domain.model.DownloadStatus.QUEUED -> "Queued"
        com.akita.app.domain.model.DownloadStatus.DOWNLOADING -> "$progress%"
        com.akita.app.domain.model.DownloadStatus.PAUSED -> "Paused"
        com.akita.app.domain.model.DownloadStatus.FAILED -> "Failed"
        com.akita.app.domain.model.DownloadStatus.CANCELLED -> "Cancelled"
        com.akita.app.domain.model.DownloadStatus.COMPLETED -> formatBytes(bytes)
    }
