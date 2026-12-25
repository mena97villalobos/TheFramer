package com.mena97villalobos.theframer.gallery

import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ImageSource
import kotlinx.serialization.Serializable

/**
 * A free-to-use painting, photograph or illustration from one of the gallery's sources, with the pieces the gallery
 * shows. [id] is the source's own identifier, unique within [source]; [key] is unique across sources.
 */
@Serializable
data class Artwork(
    val source: ArtSource,
    val id: String,
    val title: String,
    val artist: String,
    val date: String,
    val medium: String,
    val dimensions: String,
    val imageUrl: String,
    val thumbnailUrl: String,
    val objectUrl: String,
    /** This image's own licence, when the source licenses images one by one. */
    val license: String = source.license,
    /** A copy large enough to fill the phone's width, for the artwork's own screen; about 1200 px wide. */
    val previewUrl: String = thumbnailUrl,
    /** The full image's size in pixels, 0 when the source does not say. */
    val width: Int = 0,
    val height: Int = 0,
) {
    val key: String get() = "${source.name}:$id"

    fun credit(): ArtworkCredit = ArtworkCredit(
        title = title,
        artist = artist,
        date = date,
        source = source.creditName,
        sourceUrl = objectUrl,
        license = license,
    )

    fun toImageSource(): ImageSource.Remote = ImageSource.Remote(url = imageUrl, credit = credit())
}

/** Why a gallery call produced nothing. [Busy] is a source that refuses because it was asked too often. */
enum class GalleryError { Network, Timeout, Server, Busy, Malformed }

/** What a gallery call returns: the value, or the reason it failed. The client never throws. */
sealed interface GalleryResult<out T> {
    data class Success<T>(val value: T) : GalleryResult<T>

    data class Failure(val error: GalleryError) : GalleryResult<Nothing>
}
