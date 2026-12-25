package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.max

/**
 * The NASA Image and Video Library (images-api.nasa.gov, no key), images only. A search answers with each item's
 * links: the original (`canonical`) and smaller copies. The original is used when it is a JPEG or PNG (some are TIFF,
 * which Android cannot show) of at least 1920 px on its long side, so nothing is upscaled far on a 4K panel.
 *
 * NASA's images are generally not subject to US copyright, but the API has no rights field. Items whose text claims
 * a copyright are dropped, and so are those that name a Creative Commons licence: volunteers finish some of the
 * pictures, of Jupiter above all, and many of them allow no use like this one.
 */
class NasaClient(private val http: HttpClient) : PagedCollection(ArtSource.Nasa) {
    /** The featured set comes with the app, and more nebulae follow it. */
    override suspend fun load(query: String, batch: Int): ArtPage = when {
        query.isNotEmpty() -> search(query, batch)
        batch == 0 -> ArtPage(nasaCuratedPictures, hasMore = true)
        else -> search(FEATURED_SEARCH, batch - 1)
    }

    private suspend fun search(words: String, batch: Int): ArtPage {
        val answer = http.getJson<NasaSearchDto>("$API/search") {
            parameter("q", words)
            parameter("media_type", "image")
            parameter("page_size", BATCH)
            parameter("page", batch + 1)
        }.collection
        val pictures = answer.items.mapNotNull { it.toPictureOrNull() }.sortedByDescending { it.isWide }
        return ArtPage(pictures.map { it.artwork }, hasMore = (batch + 1) * BATCH < answer.metadata.totalHits)
    }

    private companion object {
        const val API = "https://images-api.nasa.gov"

        /** The term whose results had the most large landscape originals among those tried on 2026-12-20. */
        const val FEATURED_SEARCH = "nebula"

        /** The most the API sends at once: the filters leave some 60 of them. */
        const val BATCH = 100
    }
}

/** An artwork and whether it is wide, which its copies tell when the original's size is not known. */
internal class NasaPicture(val artwork: Artwork, val isWide: Boolean)

/** Originals smaller than this on their long side are left out. */
private const val MIN_LONG_SIDE = 1920

/** Items without a copy at least this wide are left out: a few have only a 75 px one. */
private const val MIN_PREVIEW_WIDTH = 300

private val DECODABLE = Regex("""\.(jpe?g|png)$""", RegexOption.IGNORE_CASE)
private val OWN_TERMS = Regex("""©|\bcopyright\b|\bCC[ -](?:BY|NC|ND|SA)\b""", RegexOption.IGNORE_CASE)
internal const val NASA_DETAILS = "https://images.nasa.gov/details"
private const val YEAR_LENGTH = 4

/** The artwork the item describes, or null when it may not be used or is too small. */
internal fun NasaItemDto.toPictureOrNull(): NasaPicture? {
    val data = data.firstOrNull()?.takeIf { it.isUsable() }
    val decodable = links.filter { DECODABLE.containsMatchIn(it.href) }
    val original = decodable.firstOrNull { it.rel == "canonical" }
    val copies = decodable.filter { it.rel != "canonical" && it.width != null && it.height != null }
    if (data == null || original == null || !isLargeEnough(original, copies)) return null
    return picture(data, original, copies.sortedBy { it.width })
}

private fun NasaDataDto.isUsable(): Boolean =
    mediaType == "image" && nasaId.isNotBlank() &&
        listOfNotNull(title, description, secondaryCreator, photographer).none { OWN_TERMS.containsMatchIn(it) }

private val NasaLinkDto.longSide: Int get() = max(width ?: 0, height ?: 0)

/**
 * Where the original gives no size, its largest copy tells: the library makes the 1920 px one only when the original
 * is that large. Of 13 items without it, 11 were smaller (2026-12-25).
 */
private fun isLargeEnough(original: NasaLinkDto, copies: List<NasaLinkDto>): Boolean {
    val largest = copies.maxByOrNull { it.longSide } ?: return false
    val known = if (original.longSide > 0) original else largest
    return known.longSide >= MIN_LONG_SIDE && (largest.width ?: 0) >= MIN_PREVIEW_WIDTH
}

private val HTML_TAG = Regex("<[^>]*>")
private val SPACES = Regex("""\s+""")

/** The first credit the item has, as plain text: some credits carry HTML line breaks. */
private fun NasaDataDto.credit(): String {
    val centre = center?.let { "NASA $it" }
    return listOfNotNull(secondaryCreator, photographer, centre)
        .map { it.replace(HTML_TAG, " ").replace(SPACES, " ").trim() }
        .firstOrNull { it.isNotBlank() && it != "NASA" } ?: "NASA"
}

/** [copies] from the narrowest to the widest. */
private fun picture(data: NasaDataDto, original: NasaLinkDto, copies: List<NasaLinkDto>): NasaPicture {
    fun atLeast(width: Int) = copies.firstOrNull { (it.width ?: 0) >= width } ?: copies.last()
    val width = original.width ?: 0
    val height = original.height ?: 0
    val artwork = Artwork(
        source = ArtSource.Nasa,
        id = data.nasaId,
        title = data.title.orEmpty().trim().ifBlank { "Untitled" },
        artist = data.credit(),
        date = data.dateCreated.orEmpty().take(YEAR_LENGTH),
        medium = "",
        dimensions = "",
        imageUrl = original.href.https(),
        thumbnailUrl = atLeast(THUMBNAIL_WIDTH).href.https(),
        objectUrl = "$NASA_DETAILS/${data.nasaId}",
        previewUrl = atLeast(PREVIEW_WIDTH).href.https(),
        width = width,
        height = height,
    )
    val shape = if (width > 0) original else copies.last()
    return NasaPicture(artwork, isWide = (shape.width ?: 0) > (shape.height ?: 0))
}

private fun String.https(): String = if (startsWith("http://")) "https://" + removePrefix("http://") else this

@Serializable
internal data class NasaSearchDto(val collection: NasaCollectionDto = NasaCollectionDto())

@Serializable
internal data class NasaCollectionDto(
    val metadata: NasaMetadataDto = NasaMetadataDto(),
    @Serializable(with = ReadableRecords::class) val items: List<NasaItemDto> = emptyList(),
)

@Serializable
internal data class NasaMetadataDto(@SerialName("total_hits") val totalHits: Int = 0)

@Serializable
internal data class NasaItemDto(
    val data: List<NasaDataDto> = emptyList(),
    val links: List<NasaLinkDto> = emptyList(),
)

@Serializable
internal data class NasaDataDto(
    @SerialName("nasa_id") val nasaId: String = "",
    @SerialName("media_type") val mediaType: String = "",
    val title: String? = null,
    val description: String? = null,
    val center: String? = null,
    @SerialName("date_created") val dateCreated: String? = null,
    @SerialName("secondary_creator") val secondaryCreator: String? = null,
    val photographer: String? = null,
)

@Serializable
internal data class NasaLinkDto(
    val href: String = "",
    val rel: String? = null,
    val width: Int? = null,
    val height: Int? = null,
)
