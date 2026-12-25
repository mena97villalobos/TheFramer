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
    private var loaded = false

    /** The saved artworks; empty until the first read finishes. */
    val saved: StateFlow<List<Artwork>> = mutableSaved.asStateFlow()

    init {
        scope.launch { lock.withLock { ensureLoaded() } }
    }

    /** Saves [artwork], or removes it when it is saved already. */
    fun toggle(artwork: Artwork) {
        scope.launch {
            lock.withLock {
                ensureLoaded()
                val without = mutableSaved.value.filterNot { it.key == artwork.key }
                val next = if (without.size == mutableSaved.value.size) listOf(artwork) + without else without
                mutableSaved.value = next
                catchingFailure { store.write(encodeArtworks(next)) }
            }
        }
    }

    private suspend fun ensureLoaded() {
        if (loaded) return
        mutableSaved.value = store.read()?.let(::decodeArtworks).orEmpty()
        loaded = true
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
