package com.bk.djapp

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var deckA: DeckPlayer
    private lateinit var deckB: DeckPlayer
    private lateinit var visual: VisualizerView
    private lateinit var bpmText: TextView
    private lateinit var analyzer: BeatAnalyzer
    private lateinit var listView: ListView
    private var songs: List<Song> = emptyList()
    private var crossfade = 0.5f
    private var eqBass = 1f
    private var activeDeck: DeckPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        deckA = DeckPlayer(this)
        deckB = DeckPlayer(this)
        buildUi()
        analyzer = BeatAnalyzer { b, m, h, beat, bpm ->
            runOnUiThread {
                visual.update(b, m, h, beat)
                if (bpm > 0) bpmText.text = "BPM: ${bpm.toInt()}"
            }
        }
        askPermissions()
    }

    private fun askPermissions() {
        val audioPerm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                        else Manifest.permission.READ_EXTERNAL_STORAGE
        val needed = listOf(audioPerm, Manifest.permission.RECORD_AUDIO)
            .filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isEmpty()) loadSongs() else requestPermissions(needed.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        loadSongs()
    }

    private fun loadSongs() {
        songs = SongScanner.scan(this)
        listView.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1,
            songs.map { "${it.title} - ${it.artist}" })
        if (songs.isEmpty()) Toast.makeText(this, "कोई गाना नहीं मिला", Toast.LENGTH_LONG).show()
    }

    private fun applyCrossfade() {
        deckA.volume = (1f - crossfade).coerceAtMost(1f) * 2f.coerceAtMost(1f)
        deckB.volume = crossfade * 2f.coerceAtMost(1f)
        deckA.volume = if (crossfade <= 0.5f) 1f else (1f - crossfade) * 2f
        deckB.volume = if (crossfade >= 0.5f) 1f else crossfade * 2f
    }

    private fun deckButtons(name: String, deck: DeckPlayer): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun btn(text: String, action: () -> Unit) = Button(this).apply {
            this.text = text
            textSize = 11f
            setOnClickListener { action() }
        }.also { row.addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
        row.addView(TextView(this).apply { text = name; setTextColor(0xFFFFFFFF.toInt()); setPadding(16, 0, 16, 0) })
        btn("█▶") { deck.play(); activeDeck = deck; analyzer.attach(deck.audioSessionId) }
        btn("⏸") { deck.pause() }
        btn("SYNC") { deck.syncTo(if (deck === deckA) deckB else deckA) }
        btn("4") { deck.loopBeats(4) }
        btn("8") { deck.loopBeats(8) }
        btn("✕") { deck.exitLoop() }
        return row
    }

    private fun slider(label: String, max: Int, start: Int, onChange: (Int) -> Unit): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        box.addView(TextView(this).apply { text = label; setTextColor(0xFFFFFFFF.toInt()); setPadding(16, 0, 16, 0) })
        val bar = SeekBar(this).apply {
            this.max = max
            progress = start
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) { onChange(p) }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        box.addView(bar, LinearLayout.LayoutParams(0, -2, 1f))
        return box
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF000000.toInt())
        }
        visual = VisualizerView(this)
        visual.setOnClickListener { visual.nextMode() }
        root.addView(visual, LinearLayout.LayoutParams(-1, 0, 3f))

        bpmText = TextView(this).apply {
            text = "BPM: --  (एनिमेशन बदलने के लिए ऊपर टैप करें)"
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }
        root.addView(bpmText)

        root.addView(deckButtons("A", deckA))
        root.addView(slider("A स्पीड", 100, 50) { deckA.setSpeed(0.5f + it / 100f * 1.0f) })
        root.addView(deckButtons("B", deckB))
        root.addView(slider("B स्पीड", 100, 50) { deckB.setSpeed(0.5f + it / 100f * 1.0f) })
        root.addView(slider("क्रॉसफ़ेडर", 100, 50) { crossfade = it / 100f; applyCrossfade() })

        listView = ListView(this)
        listView.setOnItemClickListener { _, _, pos, _ ->
            deckA.load(songs[pos])
            Toast.makeText(this, "डेक A: ${songs[pos].title}", Toast.LENGTH_SHORT).show()
        }
        listView.setOnItemLongClickListener { _, _, pos, _ ->
            deckB.load(songs[pos])
            Toast.makeText(this, "डेक B: ${songs[pos].title}", Toast.LENGTH_SHORT).show()
            true
        }
        root.addView(listView, LinearLayout.LayoutParams(-1, 0, 2f))
        setContentView(root)
    }

    override fun onDestroy() {
        super.onDestroy()
        analyzer.release()
        deckA.release()
        deckB.release()
    }
}
