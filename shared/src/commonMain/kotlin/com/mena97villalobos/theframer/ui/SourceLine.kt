package com.mena97villalobos.theframer.ui

import com.mena97villalobos.theframer.gallery.ArtSource
import com.mena97villalobos.theframer.gallery.fullName

/** One place the pictures come from: its full [name], and what it gives under which licence. */
internal data class SourceLine(val name: String, val detail: String)

/** [sources] as one line for each museum: the gallery lists a museum once for every kind of picture it takes. */
internal fun sourceLines(sources: List<ArtSource>): List<SourceLine> =
    sources.groupBy { it.creditName }.values.map { same ->
        val kinds = same.map { it.kind.label }.distinct()
        val listed = (kinds.take(1) + kinds.drop(1).map { it.lowercase() }).joinToString(", ")
        SourceLine(same.first().fullName, "$listed. ${same.map { it.license }.distinct().joinToString(", ")}")
    }
