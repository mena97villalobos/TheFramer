package com.mena97villalobos.theframer.ui

import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.PictureProblem
import com.mena97villalobos.theframer.fit.catchingFailure
import com.mena97villalobos.theframer.fit.saveToPhotos
import com.mena97villalobos.theframer.gallery.Artwork

/** Puts a copy of [artwork], as the TV would get it, into the phone's photos. */
internal fun AppServices.copyToPhotos(artwork: Artwork) = withFileOf(artwork) { file ->
    saveToPhotos(file)
    say("Saved to Photos")
}

/**
 * Runs [use] on the file a send of [artwork] uses, which is made now when there is none yet. That takes a download, so
 * a toast says so first. The work goes on when the screen is closed meanwhile, and a toast says when it failed.
 */
internal fun AppServices.withFileOf(artwork: Artwork, use: suspend (ExportedImage) -> Unit) {
    toasts.show("Getting the full picture")
    exports.keepGoing {
        catchingFailure { use(oneTap.fileFor(artwork.toImageSource())) }
            .onFailure { say((it as? PictureProblem)?.message ?: "The picture could not be prepared. Try again.") }
    }
}

/** Shows [message] at once, in place of the one that said to wait. */
private fun AppServices.say(message: String) {
    toasts.host.dismiss()
    toasts.show(message)
}
