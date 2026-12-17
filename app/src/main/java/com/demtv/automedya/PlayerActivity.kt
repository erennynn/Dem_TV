package com.demtv.automedya

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class PlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var titleView: TextView
    private var urls: ArrayList<String> = arrayListOf()
    private var names: ArrayList<String> = arrayListOf()
    private var currentIndex: Int = 0

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUI()

        urls = intent.getStringArrayListExtra("STREAM_URLS") ?: arrayListOf()
        names = intent.getStringArrayListExtra("STREAM_NAMES") ?: arrayListOf()
        currentIndex = intent.getIntExtra("CURRENT_INDEX", 0)

        if (urls.isEmpty()) {
            val singleUrl = intent.getStringExtra("STREAM_URL") ?: ""
            val singleName = intent.getStringExtra("STREAM_TITLE") ?: "Canli Yayin"
            if (singleUrl.isNotEmpty()) {
                urls.add(singleUrl)
                names.add(singleName)
            }
        }

        val rootLayout = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        playerView = PlayerView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            useController = true
            setShowNextButton(false)
            setShowPreviousButton(false)
        }
        rootLayout.addView(playerView)

        val topOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(24, 16, 24, 16)
            setBackgroundColor(0xAA0B0D12.toInt())
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        }

        val backBtn = makePillButton("← Geri", 0xFFEF4444.toInt()) { finish() }
        val prevBtn = makePillButton("⏮ Önceki", 0xFF7C3AED.toInt()) { switchChannel(-1) }
        val nextBtn = makePillButton("Sonraki ⏭", 0xFF7C3AED.toInt()) { switchChannel(1) }

        titleView = TextView(this).apply {
            text = if (names.isNotEmpty()) names[currentIndex] else "Dem TV"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(24, 0, 24, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        topOverlay.addView(backBtn)
        topOverlay.addView(titleView)
        topOverlay.addView(prevBtn)
        topOverlay.addView(nextBtn)
        rootLayout.addView(topOverlay)

        setContentView(rootLayout)

        player = ExoPlayer.Builder(this).build().also { exo ->
            playerView.player = exo
            playCurrentIndex()
        }
    }

    private fun makePillButton(label: String, bgColor: Int, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            setPadding(28, 12, 28, 12)
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 24f
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(8, 0, 8, 0)
            }
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun switchChannel(delta: Int) {
        if (urls.isEmpty()) return
        currentIndex = (currentIndex + delta + urls.size) % urls.size
        playCurrentIndex()
    }

    private fun playCurrentIndex() {
        if (urls.isEmpty()) return
        val url = urls[currentIndex]
        val title = names.getOrElse(currentIndex) { "Kanal ${currentIndex + 1}" }
        titleView.text = title
        player?.let { exo ->
            exo.setMediaItem(MediaItem.fromUri(Uri.parse(url)))
            exo.prepare()
            exo.playWhenReady = true
        }
    }

    private fun hideSystemUI() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        )
    }

    override fun onStop() {
        super.onStop()
        player?.release()
        player = null
    }
}
