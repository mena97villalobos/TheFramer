package com.mena97villalobos.theframer

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mena97villalobos.theframer.core.AndroidAppContext
import com.mena97villalobos.theframer.core.deleteOldShares
import com.mena97villalobos.theframer.core.receiveShare
import com.mena97villalobos.theframer.gallery.configureGallery
import com.mena97villalobos.theframer.ui.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AndroidAppContext.init(applicationContext)
        configureGallery(smithsonianApiKey = BuildConfig.SMITHSONIAN_API_KEY, version = BuildConfig.VERSION_NAME)
        // Restored after a process death, or opened from the recent apps, the activity still carries the intent it was
        // first started with. A picture shared then was opened then.
        val seenBefore = savedInstanceState != null || intent.hasFlag(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        if (!seenBefore) {
            deleteOldShares()
            receiveShare(intent)
        }
        // Back on the first screen puts the app away. Android does that by itself only when the launcher started it: an
        // app that a share started would be finished, and a send, or a copy on its way to Photos, would end with it.
        // Added before the content, whose own handlers are asked first.
        onBackPressedDispatcher.addCallback(this) { moveTaskToBack(true) }
        setContent { App() }
    }

    // A share while the app is running (singleTask, see the manifest).
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receiveShare(intent)
    }

    // The activity handles uiMode itself (no restart), so the bar icons are set again when light/dark changes:
    // by the phone, or by the app's own choice through the per-app night mode.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        enableEdgeToEdge()
    }
}

private fun Intent.hasFlag(flag: Int): Boolean = flags and flag != 0
