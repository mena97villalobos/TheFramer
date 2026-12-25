package com.mena97villalobos.theframer.gallery

import com.mena97villalobos.theframer.core.AndroidAppContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** From the APK's assets, which it keeps compressed: zipping the lists as well would save nothing. */
internal actual suspend fun readBundledList(list: String): String = withContext(Dispatchers.IO) {
    try {
        AndroidAppContext.get().assets.open("gallery/$list").use { it.readBytes().decodeToString() }
    } catch (_: IOException) {
        // Not the network: the app was built without this file.
        throw GalleryFailure(GalleryError.Malformed)
    }
}
