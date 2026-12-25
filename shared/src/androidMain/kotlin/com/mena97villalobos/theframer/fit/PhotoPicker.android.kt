package com.mena97villalobos.theframer.fit

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import com.mena97villalobos.theframer.core.ImageSource

@Composable
actual fun rememberPhotoPicker(onPick: (ImageSource) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            // The picker's own permission ends with the app; this one lasts, so the photo can be adjusted again another
            // day. A picker that does not offer it still opens the photo now. Android drops the oldest past its limit.
            catchingFailure { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            onPick(ImageSource.Local(uri.toString()))
        }
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}
