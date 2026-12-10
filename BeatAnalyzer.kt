package com.bk.djapp

import android.media.audiofx.Visualizer
import kotlin.math.abs
import kotlin.math.hypot

class BeatAnalyzer(private val onFrame: (bass: Float, mid: Float, high: Float, beat: Boolean, bpm: Float) -> Unit) {
    private var visualizer: Visualizer? = null
    private var avgBass = 0f
    private var lastBeatTime = 0L
    private val gaps = ArrayDeque<Long>()
    private var bpm = 0f

    fun attach(audioSessionId: Int) {
        release()
        if (audioSessionId == 0) return
        visualizer = Visualizer(audioSessionId).apply {
            captureSize = Visualizer.getCaptureSizeRange()[1]
            setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(v: Visualizer?, w: ByteArray?, rate: Int) {}
                override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, rate: Int) {
                    if (fft != null) process(fft)
                }
            }, Visualizer.getMaxCaptureRate() / 2, false, true)
            enabled = true
        }
    }

    private fun band(fft: ByteArray, fromBin: Int, toBin: Int): Float {
        var sum = 0f
        var n = 0
        var i = fromBin
        while (i < toBin && 2 * i + 1 < fft.size) {
            sum += hypot(fft[2 * i].toFloat(), fft[2 * i + 1].toFloat())
            n++
            i++
        }
        return if (n == 0) 0f else (sum / n) / 128f
    }

    private fun process(fft: ByteArray) {
        val bins = fft.size / 2
        val bass = band(fft, 1, bins / 32).coerceIn(0f, 1f)
        val mid = band(fft, bins / 32, bins / 4).coerceIn(0f, 1f)
        val high = band(fft, bins / 4, bins / 2).coerceIn(0f, 1f)

        val now = System.currentTimeMillis()
        val beat = bass > avgBass * 1.4f && bass > 0.15f && now - lastBeatTime > 250
        avgBass = avgBass * 0.9f + bass * 0.1f

        if (beat) {
            if (lastBeatTime > 0) {
                gaps.addLast(now - lastBeatTime)
                if (gaps.size > 12) gaps.removeFirst()
                val sorted = gaps.sorted()
                val median = sorted[sorted.size / 2]
                if (median > 0) {
                    var b = 60000f / median
                    while (b < 80f) b *= 2f
                    while (b > 180f) b /= 2f
                    bpm = b
                }
            }
            lastBeatTime = now
        }
        onFrame(bass, mid, high, beat, bpm)
    }

    fun release() {
        visualizer?.release()
        visualizer = null
    }
}
