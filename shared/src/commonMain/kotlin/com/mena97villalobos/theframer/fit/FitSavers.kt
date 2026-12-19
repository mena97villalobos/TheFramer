package com.mena97villalobos.theframer.fit

import androidx.compose.runtime.saveable.Saver
import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ExportedImage

/** Saves a crop (zoom and centre) across rotation and navigation; null saves nothing. */
internal val CropStateSaver: Saver<CropState?, Any> = Saver(
    save = { state -> state?.let { arrayListOf(it.zoom, it.centerX, it.centerY) } },
    restore = { saved ->
        val (zoom, centerX, centerY) = (saved as List<*>).map { it as Double }
        CropState(zoom, centerX, centerY)
    },
)

/**
 * Saves an export's file, size and byte count; null saves nothing. The credit is not saved: it comes back from
 * [credit], the source's own credit.
 */
internal fun exportedImageSaver(credit: ArtworkCredit?): Saver<ExportedImage?, Any> = Saver(
    save = { image -> image?.let { arrayListOf<Any>(it.path, it.width, it.height, it.sizeBytes) } },
    restore = { saved ->
        val (path, width, height, sizeBytes) = saved as List<*>
        ExportedImage(
            path = path as String,
            width = width as Int,
            height = height as Int,
            sizeBytes = sizeBytes as Long,
            credit = credit,
        )
    },
)
