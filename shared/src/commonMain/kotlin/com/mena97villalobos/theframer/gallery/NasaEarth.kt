package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.request.parameter

/** The list of [earthPicture]s: photographs taken from the International Space Station, chosen by eye. */
internal const val EARTH_LIST = "nasa-earth.json"

private const val ASSETS = "https://images-assets.nasa.gov/image"
private const val DETAILS = "https://images.nasa.gov/details"

internal fun earthPicture(row: BundledRow): Artwork {
    val id = row["id"]
    return Artwork(
        source = ArtSource.NasaEarth,
        id = id,
        title = row["title"],
        artist = row["credit"],
        date = row["date"],
        medium = "",
        dimensions = "",
        imageUrl = "$ASSETS/$id/$id~orig.jpg",
        previewUrl = "$ASSETS/$id/$id~medium.jpg",
        thumbnailUrl = "$ASSETS/$id/$id~small.jpg",
        objectUrl = "$DETAILS/$id",
        width = row.number("width"),
        height = row.number("height"),
    )
}

/** The words NASA's captions of such photographs share: with them a search leaves out offices and portraits. */
private const val FROM_ORBIT = "pictured from the International Space Station as it orbited"

/** The most the API sends at once. */
private const val BATCH = 100

/**
 * The part of NASA's Image and Video Library that looks down on the Earth: a [NasaClient] search for the words of its
 * captions, kept to photographs that need no enlarging on the TV.
 */
internal class NasaEarth(private val http: HttpClient) {
    /**
     * Some places are only described in other words, so a query that finds nothing with [FROM_ORBIT] is asked once
     * more on its own.
     */
    suspend fun search(query: String, batch: Int): ArtPage {
        val answer = ask("$query $FROM_ORBIT", batch).takeIf { it.metadata.totalHits > 0 } ?: ask(query, batch)
        val pictures = answer.items.mapNotNull { it.toEarthPictureOrNull() }
        return ArtPage(pictures, hasMore = (batch + 1) * BATCH < answer.metadata.totalHits)
    }

    private suspend fun ask(words: String, batch: Int): NasaCollectionDto =
        http.getJson<NasaSearchDto>("https://images-api.nasa.gov/search") {
            parameter("q", words)
            parameter("media_type", "image")
            parameter("page_size", BATCH)
            parameter("page", batch + 1)
        }.collection
}

/** The photographs the crew of the station takes are numbered so: "iss072e519565". */
private val FROM_THE_STATION = Regex("""iss\d+e\d+""", RegexOption.IGNORE_CASE)

/** People and machines, which the crew photographs too. */
private val NOT_THE_EARTH = Regex(
    """\b(?:astronauts?|cosmonauts?|\w*craft|shuttle|modules?|hardware|spacewalk\w*|solar arrays?)\b""",
    RegexOption.IGNORE_CASE,
)
private const val STATION_CREDIT = "NASA Johnson Space Center"

/** The artwork, when the item is a wide photograph of the Earth that is at least as large as the TV. */
internal fun NasaItemDto.toEarthPictureOrNull(): Artwork? {
    val about = data.firstOrNull()?.takeIf { FROM_THE_STATION.matches(it.nasaId) }
    val artwork = toPictureOrNull()?.artwork?.takeIf { it.width >= PANEL_LONG_SIDE && it.width >= it.height }
    if (about == null || artwork == null || NOT_THE_EARTH.containsMatchIn("${about.title} ${about.subject()}")) {
        return null
    }
    return artwork.copy(
        source = ArtSource.NasaEarth,
        title = about.earthTitle(),
        artist = artwork.artist.takeIf { it != "NASA JSC" } ?: STATION_CREDIT,
    )
}

/** A title that says nothing: the photograph's own number, another code, or "Earth observation taken by ...". */
private val NO_TITLE = Regex("""\S*\d\S*|Earth observations?\b.*""", RegexOption.IGNORE_CASE)

/** "iss072e519565 (Jan. 22, 2025) --- " and then what the photograph shows. */
private val CAPTION = Regex("""^\S+\s*\([^)]*\)\s*(?:-{2,3}|[–—])\s*([\s\S]+)$""")

/** Where a text stops saying what is seen and goes on to say from where. */
private val SEEN = Regex(
    """\s+(?:(?:is|are|was|were)\s(?:\w+\s)?(?:pictured|seen|viewed|photographed|featured)|in this)\b""",
)
private val SENTENCE_END = Regex("""\.\s""")

/** "(from left)", "(bottom)": notes for someone who looks at the picture beside the text. */
private val WHERE_TO_LOOK =
    Regex("""\s*\((?:at |from |cent(?:er|re) )?(?:left|right|top|bottom|cent(?:er|re))\b[^)]*\)""")
private const val LONGEST_TITLE = 100

private fun NasaDataDto.earthTitle(): String {
    val own = title.orEmpty().trim()
    val title = if (own.isEmpty() || NO_TITLE.matches(own)) subject() else beforeSeen(own) ?: own
    return title ?: "Earth from orbit"
}

/** What the caption says is seen, or null when it does not begin with that. */
private fun NasaDataDto.subject(): String? {
    val caption = CAPTION.find(description.orEmpty())?.groupValues?.get(1)
    return caption?.split(SENTENCE_END, limit = 2)?.first()?.let(::beforeSeen)
}

/** The part of [text] before it says that it is pictured, seen or viewed; null when it does not say so. */
private fun beforeSeen(text: String): String? {
    val seen = SEEN.find(text) ?: return null
    val subject = text.take(seen.range.first).replace(WHERE_TO_LOOK, "").trim(' ', ',')
    return listOf(subject, subject.substringBefore(',')).firstOrNull { it.length in 1..LONGEST_TITLE }
}
