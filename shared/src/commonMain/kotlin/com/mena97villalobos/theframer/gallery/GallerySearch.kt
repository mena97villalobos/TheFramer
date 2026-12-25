package com.mena97villalobos.theframer.gallery

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue

/**
 * What the user asks the gallery for: the text in the search field, and the [request] the grid shows. Text that is
 * only typed changes nothing yet, but every other choice searches for what the field says at that moment.
 */
@Stable
internal class GallerySearch(first: FeedRequest, typed: String = first.query) {
    var request: FeedRequest by mutableStateOf(first)
        private set
    var field: String by mutableStateOf(typed)
        private set

    /** Opens where [start] says, as far as [sources] go: on the first kind when the one it names has none. */
    constructor(start: GalleryStart, sources: List<ArtSource>) : this(
        FeedRequest(
            kind = start.kind.takeIf { kind -> sources.any { it.kind == kind } } ?: sources.first().kind,
            source = start.source.takeIf { it in sources },
            query = start.query.trim(),
        ),
    )

    /** Changes the field. Emptying it goes back to the featured works at once. */
    fun type(text: String) {
        field = text
        if (text.isEmpty()) request = request.copy(query = "")
    }

    fun submit() = ask(request.copy(query = field.trim()))

    fun clear() = ask(request.copy(query = ""))

    /** Drops text that was typed but not searched for. */
    fun leaveUnsent() {
        field = request.query
    }

    /** Goes to all collections of [kind] with the same search; the kind on the screen stays as it is. */
    fun showKind(kind: GalleryKind) {
        if (kind != request.kind) ask(FeedRequest(kind, query = field.trim()))
    }

    /** Asks only [source], or every collection of the kind when it is null. */
    fun showCollection(source: ArtSource?) = ask(request.copy(source = source, query = field.trim()))

    /** Searches for [theme], or clears it when it is the one on the screen. */
    fun toggle(theme: GalleryTheme) = ask(
        if (theme.isShownBy(request)) {
            request.copy(source = request.source.takeIf { theme.start.source == null }, query = "")
        } else {
            theme.requestFrom(request)
        },
    )

    private fun ask(next: FeedRequest) {
        field = next.query
        request = next
    }

    companion object {
        /** Keeps the search across a restart of the process, by the names of its kind and source. */
        val Saver: Saver<GallerySearch, Any> = listSaver(
            save = { with(it.request) { listOf(kind.name, source?.name.orEmpty(), query, it.field) } },
            restore = { (kind, source, query, field) ->
                val request = FeedRequest(
                    kind = GalleryKind.valueOf(kind),
                    source = ArtSource.entries.firstOrNull { it.name == source },
                    query = query,
                )
                GallerySearch(request, field)
            },
        )
    }
}
