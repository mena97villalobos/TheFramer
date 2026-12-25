package com.mena97villalobos.theframer.gallery

/** This source's full name as the gallery says it, without the "Open Access" some credit lines end in. */
internal val ArtSource.fullName: String get() = creditName.removeSuffix("Open Access").trimEnd(',', ' ')

/** What the sources of this kind are. Observatories, space agencies and map libraries are not museums. */
internal val GalleryKind.keeper: String
    get() = when (this) {
        GalleryKind.Space, GalleryKind.Maps -> "archive"
        else -> "museum"
    }

private fun count(number: Int, noun: String): String = if (number == 1) "1 $noun" else "$number ${noun}s"

/** The quiet line over the pictures: how many there are and who is still asked. It names a [query] it is given. */
internal fun FeedState.resultsLine(kind: GalleryKind, query: String = ""): String {
    val search = if (query.isBlank()) "" else " for \"$query\""
    val pictures = count(artworks.size, "picture") + search
    return when {
        artworks.isEmpty() -> "Asking ${count(asking.size, kind.keeper)}$search"
        asking.isEmpty() -> pictures
        else -> "$pictures, asking ${count(asking.size, "more ${kind.keeper}")}"
    }
}

/** What did not come while the rest did, as whole sentences; null when everything came. */
internal fun FeedState.notice(kind: GalleryKind): String? {
    val sources = when (failed.size) {
        0 -> null
        1 -> "${failed.keys.single().fullName} did not answer."
        else -> "${count(failed.size, kind.keeper)} did not answer."
    }
    val works = if (missing == 0) null else "${count(missing, "picture")} did not load."
    return listOfNotNull(sources, works).joinToString(" ").ifEmpty { null }
}

/** A sentence for the one source that was asked alone and did not answer. */
internal fun GalleryError.message(source: ArtSource): String = when (this) {
    GalleryError.Network -> "Check the connection and try again."
    GalleryError.Timeout -> "It took too long. Try again in a moment."
    GalleryError.Server, GalleryError.Malformed -> "Try again in a moment."
    GalleryError.Busy -> "${source.fullName} was asked too often. Try again in a minute."
}
