package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.jsonArray

/** The lists of [esoPicture]s and [esaPicture]s: photographs and telescope pictures chosen by eye. */
internal const val ESO_LIST = "eso.json"
internal const val ESA_LIST = "esa-webb-hubble.json"

/** How long a search may take. ESO's took up to 44 s, Webb's 13 s (2026-12-25). */
private const val SEARCH_LIMIT_MS = 60_000L

/** How long a list waits for ESO: its answers took 14 to 43 s. */
internal const val ESO_LIMIT_MS = 45_000L

/** How many records the archives send at once; they take no other number. */
private const val RECORDS = 100

/**
 * The search of ESO's picture archive or of ESA's for Webb: the two run the same software. The archives publish under
 * CC BY 4.0, so each picture carries the credit line it asks for, whole, as its artist.
 *
 * ESA's Hubble archive runs it too, but its robots.txt asks programs not to search it. Its pictures come only from the
 * list in the app.
 *
 * An answer can take longer than a list waits for one source. A search that is given up goes on, and asking again finds
 * it on its way or answered.
 */
internal class AstronomyArchive(
    private val http: HttpClient,
    private val source: ArtSource,
    /** The address of the first page of records. */
    private val records: String,
    /** What stands before the number in the address of a later page. */
    private val laterPage: String,
) {
    /** For the whole process, as the collections are. A search that fails ends nothing but itself. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private val searches = RecentMap<Pair<String, Int>, Deferred<ArtPage>>(REMEMBERED_SEARCHES)

    suspend fun search(query: String, batch: Int): ArtPage {
        val key = query to batch
        val answer = lock.withLock {
            // One that failed counts as cancelled, and is asked for again.
            val known = searches[key]?.takeUnless { it.isCancelled }
            known ?: scope.async { ask(query, batch) }.also { searches[key] = it }
        }
        return answer.await()
    }

    private suspend fun ask(query: String, batch: Int): ArtPage {
        val number = batch + 1
        val response = http.get(if (number == 1) records else "$records$laterPage/$number/") {
            parameter("search", query)
            timeout {
                requestTimeoutMillis = SEARCH_LIMIT_MS
                // Nothing comes at all until the answer is ready, and the engine gives a silent server up after 10 s.
                socketTimeoutMillis = SEARCH_LIMIT_MS
            }
        }
        // After a last page that is full there is another one to ask for, and it does not exist.
        if (number > 1 && response.status == HttpStatusCode.NotFound) return ArtPage(emptyList(), hasMore = false)
        response.requireGallerySuccess()
        // JSON that calls itself plain text, so it is read as text.
        val answer = galleryJson.parseToJsonElement(response.bodyAsText()).jsonArray
        val pictures = galleryJson.decodeFromJsonElement(ReadableRecords(ArchiveRecordDto.serializer()), answer)
        return ArtPage(pictures.mapNotNull { it.toArtworkOrNull(source) }, hasMore = answer.size >= RECORDS)
    }

    companion object {
        fun eso(http: HttpClient) =
            AstronomyArchive(http, ArtSource.Eso, "https://www.eso.org/public/images/json/", laterPage = "list")

        fun webb(http: HttpClient) =
            AstronomyArchive(http, ArtSource.EsaSpace, "https://esawebb.org/images/json/", laterPage = "page")
    }
}

/** Where an archive keeps its pictures, and the pages about them. */
private class ArchiveAddress(val images: String, val pages: String)

private val ARCHIVES = mapOf(
    "eso" to ArchiveAddress("https://cdn.eso.org/images", "https://www.eso.org/public/images"),
    "esa-webb" to ArchiveAddress("https://cdn.esawebb.org/archives/images", "https://esawebb.org/images"),
    "esa-hubble" to ArchiveAddress("https://cdn.esahubble.org/archives/images", "https://esahubble.org/images"),
)

internal fun esoPicture(row: BundledRow): Artwork = archivePicture(ArtSource.Eso, row)

internal fun esaPicture(row: BundledRow): Artwork = archivePicture(ArtSource.EsaSpace, row)

private fun archivePicture(source: ArtSource, row: BundledRow): Artwork {
    val archive = ARCHIVES.getValue(row["site"])
    val id = row["id"]
    return Artwork(
        source = source,
        id = id,
        title = row["title"],
        artist = row["credit"],
        date = row["date"].take(YEAR_LENGTH),
        medium = "",
        dimensions = "",
        imageUrl = "${archive.images}/publicationjpg/$id.jpg",
        previewUrl = "${archive.images}/screen/$id.jpg",
        thumbnailUrl = "${archive.images}/thumb700x/$id.jpg",
        objectUrl = "${archive.pages}/$id/",
        width = row.number("width"),
        height = row.number("height"),
    )
}

/** Records say when a picture was released, to the second; a year is what it can stand for. */
private const val YEAR_LENGTH = 4

/** The kinds of record to show, with what to call them. The others are drawings, collages and charts. */
private val MEDIUMS = mapOf("Photographic" to "Photograph", "Observation" to "Telescope image")

private const val FREE_LICENCE = "Creative Commons Attribution 4.0"

/** The long side of the copy the archives make for print: enough for the TV. */
private const val PUBLICATION_SIZE = 4000

/** The largest original taken where there is no such copy, in bytes. Some reach 300 MB. */
private const val LARGEST_ORIGINAL = 25_000_000L

private const val SMALLEST_WIDTH = 3000

/** The shapes of which the TV shows most, width by height; its own is 1.78. */
private const val NARROWEST = 1.3
private const val WIDEST = 2.2

/** The artwork this record stands for, or null when its licence is another one or its picture does not suit the TV. */
internal fun ArchiveRecordDto.toArtworkOrNull(source: ArtSource): Artwork? {
    val medium = MEDIUMS[type.plainText()]
    val copy = copyForTheTv()
    if (medium == null || copy == null || !rights.plainText().startsWith(FREE_LICENCE)) return null
    return Artwork(
        source = source,
        id = id,
        title = title.plainText().trimEnd('*', ' ').ifBlank { "Untitled" },
        artist = credit.plainText().replace(GLUED_THANKS, " "),
        date = date.take(YEAR_LENGTH),
        medium = medium,
        dimensions = "",
        imageUrl = copy.url,
        previewUrl = formats.screen ?: copy.url,
        thumbnailUrl = formats.thumbnail ?: formats.screen ?: copy.url,
        objectUrl = page,
        width = copy.size.width,
        height = copy.size.height,
    )
}

private class ArchiveCopy(val url: String, val size: PixelSize)

private fun ArchiveRecordDto.copyForTheTv(): ArchiveCopy? {
    val original = resources.firstOrNull { it.type == "Large" } ?: return null
    val size = PixelSize(
        width = original.dimensions.firstOrNull()?.toInt() ?: 0,
        height = original.dimensions.getOrNull(1)?.toInt() ?: 0,
    )
    val suits = size.width >= SMALLEST_WIDTH && size.width.toDouble() / size.height in NARROWEST..WIDEST
    val copy = formats.publication?.let { ArchiveCopy(it, size.fittedInto(PUBLICATION_SIZE)) }
        ?: formats.large?.takeIf { original.bytes in 1..LARGEST_ORIGINAL }?.let { ArchiveCopy(it, size) }
    return copy.takeIf { suits }
}

/** Some credits lack the space before their thanks: "M. ReiterAcknowledgement: M. H. Ozsarac". */
private val GLUED_THANKS = Regex("""(?<=\w)(?=Acknowledge?ments?:)""")

private val BYTE_LITERAL = Regex("""b(['"])([\s\S]*)\1""")
private val LITERAL_PART = Regex("""\\x([0-9a-fA-F]{2})|\\([\s\S])|[^\\]+""")
private val LITERAL_SPACES = mapOf("n" to "\n", "r" to "\r", "t" to "\t")
private const val HEX = 16

/**
 * This text on one line. ESA's archives send some texts as Python writes bytes, `b'Cat\xe2\x80\x99s Head Nebula'`:
 * those are turned back into what they stand for, "Cat's Head Nebula" with its curly apostrophe.
 */
internal fun String.plainText(): String {
    val literal = BYTE_LITERAL.matchEntire(this)?.groupValues?.get(2) ?: return onOneLine()
    val bytes = LITERAL_PART.findAll(literal).flatMap { part ->
        val (code, escaped) = part.destructured
        when {
            code.isNotEmpty() -> listOf(code.toInt(HEX).toByte())
            escaped.isNotEmpty() -> (LITERAL_SPACES[escaped] ?: escaped).encodeToByteArray().asList()
            else -> part.value.encodeToByteArray().asList()
        }
    }
    return bytes.toList().toByteArray().decodeToString().onOneLine()
}

private fun String.onOneLine(): String = split(SPACES).filter { it.isNotEmpty() }.joinToString(" ")

private val SPACES = Regex("""\s+""")

@Serializable
internal data class ArchiveRecordDto(
    @SerialName("ID") val id: String,
    @SerialName("Title") val title: String = "",
    @SerialName("Credit") val credit: String,
    @SerialName("Date") val date: String = "",
    @SerialName("Type") val type: String = "",
    @SerialName("Rights") val rights: String = "",
    @SerialName("ReferenceURL") val page: String,
    @SerialName("formats_url") val formats: ArchiveFormatsDto = ArchiveFormatsDto(),
    @SerialName("Resources") val resources: List<ArchiveResourceDto> = emptyList(),
)

/** The addresses of a picture's copies: 4000 px, the original, 1280 px and 700 px. */
@Serializable
internal data class ArchiveFormatsDto(
    @SerialName("publicationjpg") val publication: String? = null,
    @SerialName("large") val large: String? = null,
    @SerialName("screen") val screen: String? = null,
    @SerialName("thumb700x") val thumbnail: String? = null,
)

/** Pixels come as whole numbers or not: 1280.0. */
@Serializable
internal data class ArchiveResourceDto(
    @SerialName("ResourceType") val type: String = "",
    @SerialName("FileSize") val bytes: Long = 0,
    @SerialName("Dimensions") val dimensions: List<Double> = emptyList(),
)
