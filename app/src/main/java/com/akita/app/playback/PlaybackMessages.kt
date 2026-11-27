package com.akita.app.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One-shot messages from the playback service to the UI (for example when autoplay runs out of
 * songs). The service cannot touch the MediaController, so it posts here and the controller mirrors
 * the message into [PlaybackUiState.error].
 */
@Singleton
class PlaybackMessages @Inject constructor() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun post(text: String) {
        _message.value = text
    }

    fun clear() {
        _message.value = null
    }
}
