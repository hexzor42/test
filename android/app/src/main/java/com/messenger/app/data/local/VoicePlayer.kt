package com.messenger.app.data.local

import android.content.Context
import android.media.MediaPlayer

class VoicePlayer {
    private var player: MediaPlayer? = null
    var playingUrl: String? = null
        private set

    fun toggle(url: String, onDone: () -> Unit = {}) {
        if (playingUrl == url) { stop(); return }
        stop()
        player = MediaPlayer().apply {
            setDataSource(url)
            setOnCompletionListener { stop(); onDone() }
            setOnPreparedListener { start() }
            prepareAsync()
        }
        playingUrl = url
    }
    fun stop() {
        try { player?.stop(); player?.release() } catch (_: Exception) {}
        player = null; playingUrl = null
    }
    fun isPlaying(url: String) = playingUrl == url
}
