package com.mena97villalobos.theframer.gallery

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class MetObjectDto(
    @SerialName("objectID") val objectId: Int = 0,
    val title: String = "",
    val artistDisplayName: String = "",
    val objectDate: String = "",
    val primaryImage: String = "",
    val primaryImageSmall: String = "",
    val isPublicDomain: Boolean = false,
    val objectURL: String = "",
    val medium: String = "",
    val dimensions: String = "",
)

@Serializable
internal data class MetSearchDto(val objectIDs: List<Int>? = null)

/** The artwork the DTO describes, or null when it is not public domain or has no image. */
internal fun MetObjectDto.toArtworkOrNull(source: ArtSource = ArtSource.Met): Artwork? {
    if (!isPublicDomain || primaryImage.isBlank()) return null
    return Artwork(
        source = source,
        id = objectId.toString(),
        title = title.ifBlank { "Untitled" },
        artist = artistDisplayName.ifBlank { "Unknown artist" },
        date = objectDate,
        medium = medium,
        dimensions = dimensions,
        imageUrl = primaryImage,
        thumbnailUrl = primaryImageSmall.ifBlank { primaryImage },
        objectUrl = objectURL,
    )
}
