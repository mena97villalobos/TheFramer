package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlin.math.max

/**
 * Paintings of the Minneapolis Institute of Art (search.artsmia.org, no key): one request brings everything about
 * them. The server has no copy between 800 px and the original, so the original is the picture for the TV. Most are
 * 3 to 15 MB, a few reach 58 MB, and the answers do not say which: the featured ones were measured.
 */
class MiaClient(private val http: HttpClient) : PagedCollection(ArtSource.Mia) {
    override suspend fun load(query: String, batch: Int): ArtPage =
        if (query.isEmpty()) ArtPage(ask("ids/$FEATURED").artworks(), hasMore = false) else search(query, batch)

    private suspend fun search(query: String, batch: Int): ArtPage {
        // The query is a language of its own, where a colon, a quote or an upper-case NOT means something.
        val words = query.lowercase().replace(NO_WORD, " ").trim()
        if (words.isEmpty()) return ArtPage(emptyList(), hasMore = false)
        val answer = ask("$words $FREE_PAINTINGS".encodeURLPathPart(), from = batch * BATCH)
        return ArtPage(answer.artworks().wideFirst(), hasMore = (batch + 1) * BATCH < answer.found)
    }

    private suspend fun ask(path: String, from: Int = 0): MiaHitsDto =
        http.getJson<MiaAnswerDto>("https://search.artsmia.org/$path") {
            parameter("size", BATCH)
            parameter("from", from)
        }.hits

    private companion object {
        val NO_WORD = Regex("""[^\p{L}\p{N}]+""")
        const val FREE_PAINTINGS = """classification:Paintings rights_type:"Public Domain" image:valid"""

        /** Two pages' worth, so that wide paintings can lead the first. */
        const val BATCH = 40

        /** Wide paintings chosen by eye. The files were measured: 28 MB for the Olive Trees, 4 to 22 MB the others. */
        const val FEATURED = "1414,10435,10436,1218,1673,6176,52600,61319,3115,142666,1436,150688,564,128397,143758," +
            "146284,1728,144462,3263,128396,1234,124671,1413,452,10449,107003,7988,592,801,2624,35547,3221"
    }
}

/** Originals smaller than this on their long side are left out. */
private const val MIN_LONG_SIDE = 3000

private const val IMAGES = "https://img.artsmia.org/web_objects_cache"
private const val PAGES = "https://collections.artsmia.org/art"

private fun MiaHitsDto.artworks(): List<Artwork> = hits.mapNotNull { it.work.toArtworkOrNull() }

/** The artwork, when the museum gives its whole picture away and the picture is large enough. */
internal fun MiaWorkDto.toArtworkOrNull(): Artwork? {
    val isFree = rights == "Public Domain" && display == "Full"
    val hasPicture = folder.isNotBlank() && file.isNotBlank() && max(width, height) >= MIN_LONG_SIDE
    if (!isFree || !hasPicture) return null
    val image = "$IMAGES/${folder.replace('\\', '/')}/${file.removeSuffix(".jpg")}"
    return Artwork(
        source = ArtSource.Mia,
        id = id.toString(),
        title = title.trim().ifBlank { "Untitled" },
        artist = painter(),
        date = dated,
        medium = medium,
        // The size of the canvas; the frame's follows on the next lines.
        dimensions = dimension.lineSequence().first().trim(),
        imageUrl = "${image}_full.jpg",
        thumbnailUrl = "${image}_800.jpg",
        objectUrl = "$PAGES/$id",
        width = width,
        height = height,
    )
}

/**
 * Who made the picture: the first name in "Utagawa Hiroshige; Publisher: ...". Where nobody is known the museum writes
 * the place there: "Japan", "India (Mewar)", "Persia (Iran)".
 */
private fun MiaWorkDto.painter(): String {
    val name = artist.substringBefore(';').trim()
    val isPlace = country.isNotBlank() && (name.substringBefore(" (") == country || name.endsWith("($country)"))
    return if (name.isEmpty() || isPlace) "Unknown artist" else name
}

@Serializable
internal data class MiaAnswerDto(val hits: MiaHitsDto = MiaHitsDto())

@Serializable
internal data class MiaHitsDto(
    /** A number when works are asked for by their ids, and an object with the number in it for a search. */
    val total: JsonElement = JsonNull,
    @Serializable(with = ReadableRecords::class) val hits: List<MiaHitDto> = emptyList(),
) {
    /** How many works the museum found. */
    val found: Int
        get() = ((total as? JsonObject)?.get("value") ?: total).let { (it as? JsonPrimitive)?.intOrNull } ?: 0
}

@Serializable
internal data class MiaHitDto(@SerialName("_source") val work: MiaWorkDto)

@Serializable
internal data class MiaWorkDto(
    val id: Long,
    val title: String = "",
    val artist: String = "",
    val country: String = "",
    val dated: String = "",
    val medium: String = "",
    val dimension: String = "",
    @SerialName("rights_type") val rights: String = "",
    @SerialName("Rights_Image_Display") val display: String = "",
    @SerialName("image_width") val width: Int = 0,
    @SerialName("image_height") val height: Int = 0,
    @SerialName("Cache_Location") val folder: String = "",
    @SerialName("Primary_RenditionNumber") val file: String = "",
)
