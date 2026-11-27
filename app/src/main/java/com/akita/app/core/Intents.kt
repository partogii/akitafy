package com.akita.app.core

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Opens a YouTube link in Brave when installed, otherwise in whatever handles https. */
fun Context.openInBrave(url: String) {
    val uri = Uri.parse(url)
    val brave = Intent(Intent.ACTION_VIEW, uri).setPackage("com.brave.browser")
    try {
        startActivity(brave)
    } catch (_: ActivityNotFoundException) {
        val generic = Intent(Intent.ACTION_VIEW, uri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(generic)
    }
}

fun Context.shareSong(title: String, artist: String, url: String) {
    val text = buildString {
        append(title)
        if (artist.isNotBlank()) append(" · ").append(artist)
        append('\n').append(url)
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        putExtra(Intent.EXTRA_SUBJECT, title)
    }
    startActivity(Intent.createChooser(intent, "Share song"))
}
