package com.mena97villalobos.theframer.gallery

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The text of the file [list], one of the lists of works that ship with the app. */
internal expect suspend fun readBundledList(list: String): String

/** The most works a search finds. One letter is in nearly all of them, and nobody turns twenty pages. */
private const val MOST_MATCHES = 400

/** Lenient, so that a row of texts and numbers reads as a row of texts. */
private val bundledJson = Json {
    isLenient = true
    ignoreUnknownKeys = true
}

/** The file: one row of values a work, in the order of [fields], and the ids of the [featured] works. */
@Serializable
private class BundledList(val fields: List<String>, val featured: List<String>, val items: List<List<String>>)

/** One work of a list: its values by the name of their column. */
internal class BundledRow(private val columns: Map<String, Int>, private val values: List<String>) {
    /** The value in [column]; blank when it is not known, or the list has no such column. */
    operator fun get(column: String): String = columns[column]?.let(values::getOrNull).orEmpty()

    /** The number in [column]; 0 when it is not known. */
    fun number(column: String): Int = get(column).toIntOrNull() ?: 0
}

/**
 * The works of a list that ships with the app, for a source without a search the app can call. The list is read once,
 * when it is first needed and off the main thread, and kept. An unreadable one is an exception.
 */
internal class BundledWorks(
    private val toArtwork: (BundledRow) -> Artwork,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val read: suspend () -> String,
) {
    private val lock = Mutex()
    private var known: Catalogue? = null

    /** The works in which every word of [query] occurs, best matches first, or the featured ones when it is blank. */
    suspend fun find(query: String): List<Artwork> = withContext(dispatcher) {
        val rows = if (query.isBlank()) catalogue().featured else catalogue().matching(searchWords(query))
        rows.map(toArtwork)
    }

    private suspend fun catalogue(): Catalogue = lock.withLock {
        known ?: Catalogue(bundledJson.decodeFromString<BundledList>(read())).also { known = it }
    }
}

private class Catalogue(list: BundledList) {
    private val rows: List<BundledRow>
    val featured: List<BundledRow>

    /** Only a search needs them, and they take about as long to make as the list to read. */
    private val texts: List<RowText> by lazy { rows.map(::RowText) }

    init {
        val columns = list.fields.withIndex().associate { (index, name) -> name to index }
        rows = list.items.map { BundledRow(columns, it) }
        val byId = rows.associateBy { it["id"] }
        featured = list.featured.mapNotNull { byId[it] }
    }

    /** The rows that have all of [words], the best matches first and otherwise in the list's order. */
    fun matching(words: List<String>): List<BundledRow> {
        if (words.isEmpty()) return emptyList()
        return rows.zip(texts) { row, text -> row to text.match(words) }
            .filter { (_, match) -> match != null }
            .sortedBy { (_, match) -> match }
            .take(MOST_MATCHES)
            .map { (row, _) -> row }
    }
}

/** How well a work matches a search, best first. */
private enum class Match { InItsName, InItsFacts, InsideWords }

/** What a search reads in one work. */
private class RowText(row: BundledRow) {
    private val name = searchText("${row["title"]} ${row["artist"]} ${row["credit"]}")
    private val all = name + searchText("${row["medium"]} ${row["date"]} ${row["keywords"]}")

    fun match(words: List<String>): Match? = when {
        words.any { it !in all } -> null
        words.all { " $it " in name } -> Match.InItsName
        words.all { " $it " in all } -> Match.InItsFacts
        else -> Match.InsideWords
    }
}
