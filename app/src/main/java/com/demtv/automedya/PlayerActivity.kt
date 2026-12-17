package com.demtv.automedya

import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

@UnstableApi
class PlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var topBar: LinearLayout
    private val hideHandler = Handler(Looper.getMainLooper())
    private val hideRunnable = Runnable {
        topBar.animate().alpha(0f).setDuration(300).withEndAction {
            topBar.visibility = View.GONE
        }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUI()

        val streamUrl = intent.getStringExtra("STREAM_URL") ?: ""
        val streamTitle = intent.getStringExtra("STREAM_TITLE") ?: "Dem TV Oynatıcı"

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        playerView = PlayerView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            useController = true
            controllerShowTimeoutMs = 3000
            setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility ->
                if (visibility == View.VISIBLE) {
                    showTopBarAutoHide()
                } else {
                    hideHandler.removeCallbacks(hideRunnable)
                    topBar.visibility = View.GONE
                }
            })
        }
        root.addView(playerView)

        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#CC081526"))
            setPadding(32, 18, 32, 18)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        }

        val backBtn = Button(this).apply {
            text = "← Geri Dön"
            setBackgroundColor(Color.parseColor("#2196F3"))
            setTextColor(Color.WHITE)
            setPadding(36, 16, 36, 16)
            setOnClickListener { finish() }
        }

        val titleView = TextView(this).apply {
            text = "   $streamTitle"
            setTextColor(Color.WHITE)
            textSize = 18f
        }

        topBar.addView(backBtn)
        topBar.addView(titleView)
        root.addView(topBar)

        setContentView(root)

        player = ExoPlayer.Builder(this).build().also { exo ->
            playerView.player = exo
            exo.setMediaItem(MediaItem.fromUri(streamUrl))
            exo.prepare()
            exo.playWhenReady = true
        }

        showTopBarAutoHide()
    }

    private fun showTopBarAutoHide() {
        hideHandler.removeCallbacks(hideRunnable)
        topBar.animate().cancel()
        topBar.alpha = 1f
        topBar.visibility = View.VISIBLE
        hideHandler.postDelayed(hideRunnable, 3000)
    }

    private fun hideSystemUI() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUI()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            showTopBarAutoHide()
            when (event.keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> {
                    player?.seekForward()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                    player?.seekBack()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    player?.let { if (it.isPlaying) it.pause() else it.play() }
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStop() {
        super.onStop()
        hideHandler.removeCallbacks(hideRunnable)
        player?.release()
        player = null
    }
}
