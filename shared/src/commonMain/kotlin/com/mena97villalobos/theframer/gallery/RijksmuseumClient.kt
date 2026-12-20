package com.mena97villalobos.theframer.gallery

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.accept
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

private const val NIGHT_WATCH = 200107928L
private const val MILKMAID = 200108369L
private const val LITTLE_STREET = 200108371L
private const val AVERCAMP_WINTER_LANDSCAPE_WITH_ICE_SKATERS = 200108163L
private const val RUISDAEL_WINDMILL_AT_WIJK_BIJ_DUURSTEDE = 200107959L
private const val ASSELIJN_THREATENED_SWAN = 200108146L
private const val REMBRANDT_JEWISH_BRIDE = 200107934L
private const val STEEN_MERRY_FAMILY = 200108012L
private const val PIENEMAN_BATTLE_OF_WATERLOO = 200107874L
private const val VAN_DER_HELST_BANQUET_AT_THE_CROSSBOWMENS_GUILD = 200109366L
private const val REMBRANDT_SYNDICS = 200107929L
private const val CODDE_MEAGRE_COMPANY = 200109350L
private const val CLAESZ_STILL_LIFE_WITH_A_TURKEY_PIE = 200109183L
private const val REMBRANDT_LANDSCAPE_WITH_A_STONE_BRIDGE = 200106038L
private const val BERCKHEYDE_GOLDEN_BEND_IN_THE_HERENGRACHT = 20013086L
private const val VAN_BASSEN_GREAT_ASSEMBLY_OF_1651 = 200111714L
private const val MAUVE_MORNING_RIDE_ALONG_THE_BEACH = 200109454L
private const val VAN_DE_VENNE_FISHING_FOR_SOULS = 200108516L
private const val VAN_GOGH_FARMING_VILLAGE_AT_TWILIGHT = 200109305L
private const val BREITNER_GIRL_IN_A_WHITE_KIMONO = 200108304L

/**
 * Famous Rijksmuseum paintings, by the numeric part of their persistent identifier (`https://id.rijksmuseum.nl/<id>`).
 * Checked against the live API on 2026-12-19: each was found through the Search API (by object number, title or
 * creator) and its `edm-framed` record has type painting, `edmRights` the Public Domain Mark 1.0 and an `isShownBy`
 * IIIF image. Mostly landscape, since the Frame is 16:9; The Milkmaid and The Little Street are portrait, Girl in a
 * White Kimono nearly square.
 */
internal object RijksmuseumCuratedArtworks {
    val ids: List<Long> = listOf(
        NIGHT_WATCH, // SK-C-5
        MILKMAID, // SK-A-2344
        LITTLE_STREET, // SK-A-2860
        AVERCAMP_WINTER_LANDSCAPE_WITH_ICE_SKATERS, // SK-A-1718
        RUISDAEL_WINDMILL_AT_WIJK_BIJ_DUURSTEDE, // SK-C-211
        ASSELIJN_THREATENED_SWAN, // SK-A-4
        REMBRANDT_JEWISH_BRIDE, // SK-C-216
        STEEN_MERRY_FAMILY, // SK-C-229
        PIENEMAN_BATTLE_OF_WATERLOO, // SK-A-1115
        VAN_DER_HELST_BANQUET_AT_THE_CROSSBOWMENS_GUILD, // SK-C-2
        REMBRANDT_SYNDICS, // SK-C-6
        CODDE_MEAGRE_COMPANY, // SK-C-374
        CLAESZ_STILL_LIFE_WITH_A_TURKEY_PIE, // SK-A-4646
        REMBRANDT_LANDSCAPE_WITH_A_STONE_BRIDGE, // SK-A-1935
        BERCKHEYDE_GOLDEN_BEND_IN_THE_HERENGRACHT, // SK-A-5003
        VAN_BASSEN_GREAT_ASSEMBLY_OF_1651, // SK-C-1350
        MAUVE_MORNING_RIDE_ALONG_THE_BEACH, // SK-A-3602
        VAN_DE_VENNE_FISHING_FOR_SOULS, // SK-A-447
        VAN_GOGH_FARMING_VILLAGE_AT_TWILIGHT, // SK-A-3307
        BREITNER_GIRL_IN_A_WHITE_KIMONO, // SK-A-3584
    )
}

/**
 * The Rijksmuseum's Data Services (no key). Search is the Linked Art Search API at `/search/collection`, asked for
 * paintings with an image, once by title and once by creator; each hit is resolved at `/{id}` in the `edm-framed`
 * profile, the one profile that carries the English title alongside rights, image and object number in one request
 * (the `dc` profile has the Dutch title only). Only records whose `edmRights` is the Public Domain Mark or CC0 are
 * kept: `imageAvailable` alone also matches in-copyright paintings. [Artwork.id] is the numeric identifier.
 * At most [maxConcurrent] requests are in flight. Successful lookups are cached in memory.
 */
class RijksmuseumClient(
    private val http: HttpClient,
    private val baseUrl: String = BASE_URL,
    maxConcurrent: Int = MAX_CONCURRENT,
    private val featuredIds: List<Long> = RijksmuseumCuratedArtworks.ids,
) : ArtCollection {
    override val source: ArtSource = ArtSource.Rijksmuseum

    private val permits = Semaphore(maxConcurrent)
    private val cacheLock = Mutex()
    private val cache = mutableMapOf<Long, Artwork?>()

    /** The painting with [id]; Success(null) when it has no image, is not public domain, or does not exist. */
    suspend fun artwork(id: Long): GalleryResult<Artwork?> {
        cacheLock.withLock { if (cache.containsKey(id)) return GalleryResult.Success(cache[id]) }
        val result = permits.withPermit { fetchObject(id) }
        if (result is GalleryResult.Success) cacheLock.withLock { cache[id] = result.value }
        return result
    }

    /** The public-domain paintings among [ids], in order. Failure only when nothing could be loaded at all. */
    suspend fun artworks(ids: List<Long>): GalleryResult<List<Artwork>> = collectArtworks(ids) { artwork(it) }

    override suspend fun featured(): GalleryResult<List<Artwork>> = artworks(featuredIds)

    /**
     * Paintings whose title or artist matches [query]: the title and creator hits interleaved, without repeats, at
     * most [SEARCH_LIMIT]. Failure only when both searches fail.
     */
    override suspend fun search(query: String): GalleryResult<List<Artwork>> {
        val term = query.trim()
        if (term.isEmpty()) return GalleryResult.Success(emptyList())
        val (byTitle, byCreator) = coroutineScope {
            val title = async { searchIds("title", term) }
            val creator = async { searchIds("creator", term) }
            title.await() to creator.await()
        }
        return if (byTitle is GalleryResult.Failure && byCreator is GalleryResult.Failure) {
            byTitle
        } else {
            val lists = listOf(byTitle, byCreator).map { (it as? GalleryResult.Success)?.value.orEmpty() }
            artworks(interleave(lists).distinct().take(SEARCH_LIMIT))
        }
    }

    fun close() = http.close()

    private suspend fun searchIds(field: String, term: String): GalleryResult<List<Long>> = permits.withPermit {
        guardedGallery {
            val response = http.get("$baseUrl/search/collection") {
                parameter(field, term)
                parameter("type", "painting")
                parameter("imageAvailable", "true")
            }
            response.requireGallerySuccess()
            response.body<RijksSearchDto>().orderedItems.mapNotNull { it.id.substringAfterLast('/').toLongOrNull() }
        }
    }

    private suspend fun fetchObject(id: Long): GalleryResult<Artwork?> = guardedGallery {
        val response = http.get("$baseUrl/$id") {
            parameter("_profile", PROFILE)
            accept(LINKED_DATA_JSON)
        }
        if (response.status == HttpStatusCode.NotFound) return@guardedGallery null
        response.requireGallerySuccess()
        response.body<RijksRecordDto>().toArtworkOrNull(id.toString())
    }

    private fun interleave(lists: List<List<Long>>): List<Long> {
        val longest = lists.maxOf { it.size }
        return (0 until longest).flatMap { index -> lists.mapNotNull { it.getOrNull(index) } }
    }

    companion object {
        /** Serves both the search and the identifier resolver (`id.rijksmuseum.nl` answers the same paths). */
        const val BASE_URL = "https://data.rijksmuseum.nl"
        const val MAX_CONCURRENT = 4
        const val SEARCH_LIMIT = GALLERY_SEARCH_LIMIT
        private const val PROFILE = "edm-framed"
        private val LINKED_DATA_JSON = ContentType("application", "ld+json")
    }
}
