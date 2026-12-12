package com.akita.app.cast

import android.content.Context
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManager
import com.google.android.gms.cast.framework.SessionManagerListener

class CastSessionHelper(context: Context) {
    private val castContext = CastContext.getSharedInstance(context)
    private val sessionManager: SessionManager = castContext.sessionManager

    var onSessionStartedCallback: (() -> Unit)? = null

    private val listener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) {
            onSessionStartedCallback?.invoke()
        }
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {}
        override fun onSessionEnded(session: CastSession, error: Int) {}
        override fun onSessionStarting(session: CastSession) {}
        override fun onSessionStartFailed(session: CastSession, error: Int) {}
        override fun onSessionEnding(session: CastSession) {}
        override fun onSessionResuming(session: CastSession, sessionId: String) {}
        override fun onSessionResumeFailed(session: CastSession, error: Int) {}
        override fun onSessionSuspended(session: CastSession, reason: Int) {}
    }

    fun addListener() = sessionManager.addSessionManagerListener(listener, CastSession::class.java)
    fun removeListener() = sessionManager.removeSessionManagerListener(listener, CastSession::class.java)
    fun loadMedia(url: String, title: String, artist: String) {
        val session = sessionManager.currentCastSession ?: return
        val mediaInfo = com.google.android.gms.cast.MediaInfo.Builder(url)
            .setStreamType(com.google.android.gms.cast.MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType("audio/mpeg")
            .setMetadata(com.google.android.gms.cast.MediaMetadata(com.google.android.gms.cast.MediaMetadata.MEDIA_TYPE_MUSIC_TRACK).apply {
                putString(com.google.android.gms.cast.MediaMetadata.KEY_TITLE, title)
                putString(com.google.android.gms.cast.MediaMetadata.KEY_ARTIST, artist)
            })
            .build()
        session.remoteMediaClient?.load(mediaInfo)
    }

    fun play() { sessionManager.currentCastSession?.remoteMediaClient?.play() }
    fun pause() { sessionManager.currentCastSession?.remoteMediaClient?.pause() }
    fun seek(positionMs: Long) {
        sessionManager.currentCastSession?.remoteMediaClient?.seek(
            com.google.android.gms.cast.MediaSeekOptions.Builder().setPosition(positionMs).build()
        )
    }
    fun setVolume(volume: Double) { sessionManager.currentCastSession?.setVolume(volume) }
    fun isCasting(): Boolean = sessionManager.currentCastSession != null
}
