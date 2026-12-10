package com.bk.djapp

import android.content.Context
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Handler
import android.os.Looper

class DeckPlayer(private val context: Context) {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var loopStart = -1
    private var loopEnd = -1
    var volume = 1f
        set(value) { field = value.coerceIn(0f, 1f); player?.setVolume(field, field) }
    var speed = 1f
        private set
    var baseBpm = 120f

    val audioSessionId: Int get() = player?.audioSessionId ?: 0
    val isPlaying: Boolean get() = player?.isPlaying == true
    val currentBpm: Float get() = baseBpm * speed

    fun load(song: Song) {
        player?.release()
        player = MediaPlayer.create(context, song.uri)?.also { it.setVolume(volume, volume) }
    }

    fun play() { player?.start(); handler.post(loopCheck) }
    fun pause() { player?.pause() }

    fun setSpeed(s: Float) {
        speed = s.coerceIn(0.5f, 2f)
        player?.let {
            val wasPlaying = it.isPlaying
            it.playbackParams = PlaybackParams().setSpeed(speed)
            if (!wasPlaying) it.pause()
        }
    }

    fun syncTo(other: DeckPlayer) {
        if (baseBpm > 0f) setSpeed(other.currentBpm / baseBpm)
    }

    fun loopBeats(beats: Int) {
        val p = player ?: return
        val beatMs = (60000f / currentBpm).toInt()
        loopStart = p.currentPosition
        loopEnd = loopStart + beatMs * beats
    }

    fun exitLoop() { loopStart = -1; loopEnd = -1 }

    private val loopCheck = object : Runnable {
        override fun run() {
            val p = player ?: return
            if (loopEnd > 0 && p.currentPosition >= loopEnd) p.seekTo(loopStart)
            if (p.isPlaying) handler.postDelayed(this, 10)
        }
    }

    fun release() { player?.release(); player = null }
}
