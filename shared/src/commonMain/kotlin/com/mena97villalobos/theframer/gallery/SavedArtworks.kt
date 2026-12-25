package com.mena97villalobos.theframer.gallery

import androidx.compose.runtime.Stable
import com.mena97villalobos.theframer.core.TextStore
import com.mena97villalobos.theframer.fit.catchingFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray

private val savedJson = Json { ignoreUnknownKeys = true }

/** The artworks the user saved, newest first, kept in [store]. Changes are written one after another in [scope]. */
@Stable
class SavedArtworks internal constructor(private val store: TextStore, private val scope: CoroutineScope) {
    private val mutableSaved = MutableStateFlow<List<Artwork>>(emptyList())
    private val lock = Mutex()
    private val loaded = MutableStateFlow(false)

    /** The saved artworks; empty until the first read finishes. */
    val saved: StateFlow<List<Artwork>> = mutableSaved.asStateFlow()

    /** Whether that first read is over, and an empty list means that nothing is saved. */
    val isLoaded: StateFlow<Boolean> = loaded.asStateFlow()

    init {
        change { it }
    }

    /** Saves [artwork], or removes it when it is saved already. */
    fun toggle(artwork: Artwork) = change { all ->
        if (all.any { it.key == artwork.key }) all.filterNot { it.key == artwork.key } else listOf(artwork) + all
    }

    /** Puts [artwork] back at [place], where it was before it was removed. Does nothing when it is saved again. */
    fun restore(artwork: Artwork, place: Int) = change { all ->
        if (all.any { it.key == artwork.key }) all else all.toMutableList().apply { add(minOf(place, size), artwork) }
    }

    private fun change(next: (List<Artwork>) -> List<Artwork>) {
        scope.launch {
            lock.withLock {
                if (!loaded.value) {
                    mutableSaved.value = store.read()?.let(::decodeArtworks).orEmpty()
                    loaded.value = true
                }
                val before = mutableSaved.value
                mutableSaved.value = next(before)
                if (mutableSaved.value != before) catchingFailure { store.write(encodeArtworks(mutableSaved.value)) }
            }
        }
    }
}

internal fun encodeArtworks(artworks: List<Artwork>): String = savedJson.encodeToString(artworks)

/** The artworks in [text], leaving out any this version cannot read (a source it no longer has, for example). */
internal fun decodeArtworks(text: String): List<Artwork> {
    val entries = catchingFailure { savedJson.parseToJsonElement(text) as JsonArray }.getOrNull().orEmpty()
    return entries.mapNotNull { entry ->
        catchingFailure { savedJson.decodeFromJsonElement(Artwork.serializer(), entry) }.getOrNull()
    }
}
