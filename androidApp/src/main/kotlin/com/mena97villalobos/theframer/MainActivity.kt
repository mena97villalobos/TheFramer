package com.mena97villalobos.theframer

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mena97villalobos.theframer.core.AndroidAppContext
import com.mena97villalobos.theframer.gallery.configureGallery
import com.mena97villalobos.theframer.ui.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AndroidAppContext.init(applicationContext)
        configureGallery(smithsonianApiKey = BuildConfig.SMITHSONIAN_API_KEY)
        setContent { App() }
    }

    // The activity handles uiMode itself (no restart), so the bar icons are set again when light/dark changes:
    // by the phone, or by the app's own choice through the per-app night mode.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        enableEdgeToEdge()
    }
}
