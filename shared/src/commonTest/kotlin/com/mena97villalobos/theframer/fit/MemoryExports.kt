package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.ExportedImage

/** An exports folder in memory. [write] makes a new file each time, as the real export does. */
internal class MemoryExports : ExportFiles {
    val files = mutableListOf<ExportedImage>()
    var written = 0
        private set

    override suspend fun list(): List<ExportedImage> = files.toList()

    override suspend fun delete(path: String) {
        files.removeAll { it.path == path }
    }

    fun write(crop: PictureCrop): ExportedImage = ExportedImage(
        path = "/exports/${written++}.jpg",
        width = 3840,
        height = 2160,
        sizeBytes = 9,
        source = crop.original.source,
    ).also { files.add(0, it) }
}
