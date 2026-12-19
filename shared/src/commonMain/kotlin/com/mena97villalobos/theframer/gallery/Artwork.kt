package com.mena97villalobos.theframer.gallery

import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ImageSource

const val MET_SOURCE_NAME = "The Metropolitan Museum of Art, Open Access (CC0)"
const val MET_LICENSE = "CC0 1.0 Universal (public domain)"

/** A public-domain painting from The Met, with the pieces the gallery shows. */
data class Artwork(
    val id: Int,
    val title: String,
    val artist: String,
    val date: String,
    val medium: String,
    val dimensions: String,
    val imageUrl: String,
    val thumbnailUrl: String,
    val objectUrl: String,
) {
    fun credit(): ArtworkCredit = ArtworkCredit(
        title = title,
        artist = artist,
        date = date,
        source = MET_SOURCE_NAME,
        sourceUrl = objectUrl,
        license = MET_LICENSE,
    )

    fun toImageSource(): ImageSource.Remote = ImageSource.Remote(url = imageUrl, credit = credit())
}

/** Why a gallery call produced nothing. */
enum class GalleryError { Network, Timeout, Server, Malformed }

/** What a gallery call returns: the value, or the reason it failed. The client never throws. */
sealed interface GalleryResult<out T> {
    data class Success<T>(val value: T) : GalleryResult<T>

    data class Failure(val error: GalleryError) : GalleryResult<Nothing>
}
