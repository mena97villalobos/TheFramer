package com.mena97villalobos.theframer.core

import android.content.ClipData
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File

/** After the application id: the authority the manifest declares its FileProvider under. */
private const val PROVIDER_SUFFIX = ".files"

@Composable
internal actual fun rememberShareImage(): (image: ExportedImage, title: String) -> Unit {
    val context = LocalContext.current
    return remember(context) {
        { image, title ->
            // The provider knows the exports folder only (res/xml/shared_files.xml), so no other file can go out.
            val uri = FileProvider.getUriForFile(context, context.packageName + PROVIDER_SUFFIX, File(image.path))
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TITLE, title)
                // ESO and ESA ask for their credit wherever a picture goes, so it goes with it.
                image.credit?.let { putExtra(Intent.EXTRA_TEXT, it.asText()) }
                // The clip gives the share sheet its preview, and carries the read grant through it.
                clipData = ClipData.newUri(context.contentResolver, title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(send, null).apply {
                // This app takes shared pictures too, and offering it here would lead in a circle.
                val self = context.packageManager.getLaunchIntentForPackage(context.packageName)?.component
                putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, listOfNotNull(self).toTypedArray())
            }
            context.startActivity(chooser)
        }
    }
}
