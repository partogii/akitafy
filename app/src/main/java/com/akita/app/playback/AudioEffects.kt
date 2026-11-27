package com.akita.app.playback

object AudioEffects {
    @Volatile
    var reverbPreset: String = "Off"

    @Volatile
    var apply: ((String) -> Unit)? = null
}
