package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.ExportedImage

/** An exports folder in memory. [write] makes a new file each time, as the real export does. */
internal class MemoryExports : ExportFiles {
    private val kept = mutableListOf<Pair<ExportedImage, ExportNote>>()
    var written = 0
        private set

    override suspend fun list(): List<ExportedImage> = kept.map { it.first }

    override suspend fun reuse(matches: (ExportNote) -> Boolean): ExportedImage? {
        val found = kept.firstOrNull { matches(it.second) } ?: return null
        kept.remove(found)
        kept.add(0, found)
        return found.first
    }

    override suspend fun delete(path: String) {
        kept.removeAll { it.first.path == path }
    }

    fun write(crop: PictureCrop): ExportedImage {
        val note = ExportNote(crop)
        val file = ExportedImage(
            path = "/exports/${written++}.jpg",
            width = 3840,
            height = 2160,
            sizeBytes = 9,
            credit = note.credit,
            source = note.source,
            adjustment = note.part?.encode(),
        )
        kept.add(0, file to note)
        return file
    }
}
