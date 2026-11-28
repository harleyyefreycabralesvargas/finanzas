package com.arley.finanzas.ui

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.ComponentActivity
import com.arley.finanzas.R

/** Reproduce el video tutorial incluido en la app (res/raw/tutorial.mp4). Funciona sin internet. */
class TutorialActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val video = VideoView(this)
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(video, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
        }
        setContentView(root)
        video.setMediaController(MediaController(this).also { it.setAnchorView(video) })
        video.setVideoURI(Uri.parse("android.resource://$packageName/${R.raw.tutorial}"))
        video.setOnCompletionListener { finish() }
        video.start()
    }
}
