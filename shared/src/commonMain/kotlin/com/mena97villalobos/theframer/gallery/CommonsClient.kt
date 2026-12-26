package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** JPEGs wider than the TV that nobody has to be asked or named for. */
private const val FREE_AND_LARGE = "filemime:image/jpeg filew:>3840 fileh:>2160 haslicense:unrestricted"

/** Which part of Wikimedia Commons a [CommonsClient] reads. */
internal class CommonsScope(
    val source: ArtSource,
    /** The numbers of the pages shown first, chosen by eye, with a title where the page's own says little. */
    val chosen: Map<Long, String?>,
    /** The search that goes on after the chosen ones, most linked first; null to end with them. */
    val more: String?,
    /** What a query is narrowed to, so that it finds pictures for a wall and not everything there is. */
    val within: String,
) {
    companion object {
        /**
         * Photographs from Unsplash's time under CC0, and for a search also what the community marked as good. The
         * numbers were read off a search for landscapes on 2026-12-25, as the paintings' and the maps' were.
         */
        val Photographs = CommonsScope(
            source = ArtSource.CommonsPhotographs,
            chosen = listOf<Long>(
                61361799, 61730997, 61797653, 61704243, 61760690, 79216833, 61895379, 61907816, 82512410, 61895961,
                61898704, 79216579, 61908700, 61656040, 48736202, 58803654, 61870423, 58832392, 61894448, 58802552,
                62071526, 62098672, 47934081, 61767656, 82520656, 62229449, 61806888, 62216888, 47758445, 61896187,
            ).associateWith { null },
            more = "landscape hastemplate:Unsplash",
            within = """incategory:"Images from Unsplash|Quality images|Featured pictures on Wikimedia Commons|""" +
                """Valued images" -hastemplate:Artwork""",
        )

        val Paintings = CommonsScope(
            source = ArtSource.CommonsPaintings,
            chosen = listOf<Long>(
                25498286, 22189570, 22007531, 21856725, 21854187, 22264597, 24334880, 21914112, 23282518, 22144841,
                21996886, 23905070, 22148069, 29840616, 21897652, 22632310, 21993349, 39845627, 22491007, 35465087,
                21915341, 151879, 22175173, 21991114, 22152243, 21894944, 21871301, 38583612, 21987766, 22178632,
                21986161, 24838418, 23282214, 21977254,
            ).associateWith { if (it == 22189570L) "The Hunters in the Snow" else null },
            more = """landscape incategory:"Google Art Project paintings"""",
            // The second category holds an atlas of 24 volumes as well, sheet by sheet.
            within = """incategory:"Google Art Project paintings|Artworks with Wikidata item" """ +
                """-intitle:"Atlas Van der Hagen"""",
        )

        /** Heinrich Berann's painted national parks lead; the old maps after them are known by Latin or file names. */
        val Maps = CommonsScope(
            source = ArtSource.CommonsMaps,
            chosen = mapOf(
                80836760L to null,
                2061644L to "Maris Pacifici, the Pacific Ocean",
                80836767L to null,
                698773L to "The world as a clover leaf",
                80836771L to null,
                42042307L to "Nova totius terrarum orbis, a map of the world",
                80836765L to null,
                169965756L to "Universi orbis, the whole world",
                7180814L to "California as an island",
                33327710L to "The city of Goa",
                69609231L to "The bay of Santiago de Cuba",
                69566978L to "New Netherland, Virginia and New England",
                69795530L to "The island of Cuba",
                7301496L to "Hispaniola and Puerto Rico",
                8114687L to "Delaware Bay",
            ),
            more = null,
            within = "hastemplate:Map",
        )
    }
}

/**
 * Wikimedia Commons, through MediaWiki's API (no key): photographs, paintings from museums without a usable API of
 * their own, and the one search for old maps. Only files in the public domain or under CC0 are asked for, and each
 * record is checked again.
 *
 * Wikimedia allows a client that says whose it is about 200 requests a minute, and any other ten: see
 * [galleryUserAgentFor]. A page is one request, a refusal is not tried again, and the pictures come from the copies its
 * servers keep ready: an original can be 380 MB.
 */
internal class CommonsClient(private val http: HttpClient, private val scope: CommonsScope) :
    PagedCollection(scope.source) {
    override suspend fun load(query: String, batch: Int): ArtPage = when {
        query.isNotEmpty() -> find(query, batch)
        batch == 0 -> chosen()
        else -> search("${scope.more} $FREE_AND_LARGE", "incoming_links_desc", batch - 1, List<Artwork>::fitting)
    }

    private suspend fun chosen(): ArtPage {
        val pages = ask { parameter("pageids", scope.chosen.keys.joinToString("|")) }.pages.associateBy { it.id }
        val works = scope.chosen.mapNotNull { (id, title) ->
            val work = pages[id]?.toArtworkOrNull(scope.source)
            if (title == null) work else work?.copy(title = title)
        }
        return ArtPage(works, hasMore = scope.more != null)
    }

    private suspend fun find(query: String, batch: Int): ArtPage {
        val words = query.asSearchWords()
        if (words.isEmpty()) return ArtPage(emptyList(), hasMore = false)
        return search("$words ${scope.within} $FREE_AND_LARGE", "relevance", batch, List<Artwork>::wideFirst)
    }

    private suspend fun search(
        words: String,
        order: String,
        batch: Int,
        arrange: (List<Artwork>) -> List<Artwork>,
    ): ArtPage {
        val answer = ask {
            parameter("generator", "search")
            parameter("gsrnamespace", FILES)
            parameter("gsrsearch", words)
            parameter("gsrsort", order)
            parameter("gsrlimit", BATCH)
            parameter("gsroffset", batch * BATCH)
        }
        // The pages come in no order; the index says which one the search put first.
        val works = answer.pages.sortedBy { it.index }.mapNotNull { it.toArtworkOrNull(scope.source) }
        return ArtPage(arrange(works), hasMore = answer.hasMore)
    }

    private suspend fun ask(parameters: HttpRequestBuilder.() -> Unit): CommonsAnswerDto =
        http.getJson<CommonsAnswerDto>("https://commons.wikimedia.org/w/api.php") {
            parameter("action", "query")
            parameter("format", "json")
            parameter("formatversion", 2)
            parameter("prop", "imageinfo")
            parameter("iiprop", "url|size|extmetadata")
            parameter("iiurlwidth", READY_WIDTH)
            parameter("iiextmetadatafilter", "ObjectName|Artist|DateTimeOriginal|License")
            parameters()
        }.also { if (it.error != null) throw GalleryFailure(GalleryError.Server) }

    private companion object {
        /** The number of the part of the wiki that holds the files. */
        const val FILES = 6

        /** The most that is allowed at once, so that a page is one request. */
        const val BATCH = 50
    }
}

/** What the search's own language would read as a command: quotes, brackets, a colon, a word with a minus before it. */
private val COMMANDS = Regex("""["()\[\]{}|:~*\\/]|(?<=^|\s)[-!]+""")
private val OPERATORS = setOf("AND", "OR", "NOT")

private fun String.asSearchWords(): String =
    replace(COMMANDS, " ").split(' ').filter { it.isNotBlank() && it !in OPERATORS }.joinToString(" ")

/** The shapes of which the TV shows most, width by height. */
private const val NARROWEST = 1.25
private const val WIDEST = 2.0

private fun List<Artwork>.fitting(): List<Artwork> = filter { it.width.toDouble() / it.height in NARROWEST..WIDEST }

/** The widths Wikimedia keeps copies in. The first is asked for; the others differ from it in this number alone. */
private const val READY_WIDTH = 500
private const val READY_PREVIEW = 1280
private const val READY_COPY = "/${READY_WIDTH}px-"

/** The licences that ask for nothing, as Commons writes them. */
private val FREE = mapOf("pd" to PUBLIC_DOMAIN, "cc0" to CC0)

/** A part of a painting that is kept in tiles. */
private val TILE = Regex("""-x\d+-y\d+""")

/** The artwork on this page, or null when its licence asks for something or it has no copy as wide as the TV. */
internal fun CommonsPageDto.toArtworkOrNull(source: ArtSource): Artwork? {
    val file = info.firstOrNull { READY_COPY in it.copy && it.width > PANEL_LONG_SIDE }
    val license = FREE[file?.about?.text("License")]
    if (file == null || license == null || TILE.containsMatchIn(title)) return null
    val caption = commonsCaption(title, file.about::text, source.kind)
    val copy = file.copy.substringBefore('?')
    return Artwork(
        source = source,
        id = id.toString(),
        title = caption.title,
        artist = caption.artist,
        date = caption.date,
        medium = "",
        dimensions = "",
        imageUrl = copy.replace(READY_COPY, "/${PANEL_LONG_SIDE}px-"),
        previewUrl = copy.replace(READY_COPY, "/${READY_PREVIEW}px-"),
        thumbnailUrl = copy,
        objectUrl = file.page,
        license = license,
        width = file.width,
        height = file.height,
    )
}

@Serializable
internal data class CommonsAnswerDto(
    val query: CommonsQueryDto = CommonsQueryDto(),
    @SerialName("continue") val rest: CommonsRestDto = CommonsRestDto(),
    val error: JsonObject? = null,
) {
    val pages: List<CommonsPageDto> get() = query.pages

    /** The answer can also go on within the pages it has, which is not another page of results. */
    val hasMore: Boolean get() = rest.offset != null
}

/** A search that finds nothing has no pages at all. */
@Serializable
internal data class CommonsQueryDto(
    @Serializable(with = ReadableRecords::class) val pages: List<CommonsPageDto> = emptyList(),
)

@Serializable
internal data class CommonsRestDto(@SerialName("gsroffset") val offset: Int? = null)

@Serializable
internal data class CommonsPageDto(
    @SerialName("pageid") val id: Long,
    val title: String,
    val index: Int = 0,
    @SerialName("imageinfo") val info: List<CommonsFileDto> = emptyList(),
)

@Serializable
internal data class CommonsFileDto(
    val width: Int = 0,
    val height: Int = 0,
    @SerialName("thumburl") val copy: String = "",
    @SerialName("descriptionurl") val page: String = "",
    @SerialName("extmetadata") val about: Map<String, CommonsValueDto> = emptyMap(),
)

/** One thing Commons knows about a file, as HTML. */
@Serializable
internal data class CommonsValueDto(val value: String = "")

private fun Map<String, CommonsValueDto>.text(name: String): String = get(name)?.value.orEmpty()
