package com.mena97villalobos.theframer.fit

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mena97villalobos.theframer.core.TextStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

/**
 * What the colours of a margin look like: as the TV said its own mats do, kept in [store] since the TV was connected
 * last, and by the values of a 2022 Frame until one said so.
 */
@Stable
class MarginPalette internal constructor(private val store: TextStore, private val scope: CoroutineScope) {
    private val lock = Mutex()
    private var isTold = false

    /** The TV's colours, by its names for them. */
    private var ofTv: Map<String, Int> by mutableStateOf(emptyMap())

    init {
        scope.launch {
            val stored = lock.withLock { store.read() }?.let(::decodeColours)
            // What the TV said while the file was being read is newer.
            if (stored != null && !isTold) ofTv = stored
        }
    }

    /** What [colour] looks like, opaque. */
    internal fun argbOf(colour: MarginColour): Int = colour.tvName?.let(ofTv::get) ?: colour.argb

    /** [margin] in what its colour looks like now. */
    internal fun current(margin: FrameMargin): FrameMargin = margin.copy(argb = argbOf(margin.colour))

    /** Keeps the [colours] the TV gave for its mats, by its names. */
    internal fun learn(colours: Map<String, Int>) {
        if (colours.isEmpty() || colours == ofTv) return
        isTold = true
        ofTv = colours
        scope.launch { lock.withLock { catchingFailure { store.write(Json.encodeToString(ofTv)) } } }
    }
}

private fun decodeColours(text: String): Map<String, Int>? =
    catchingFailure { Json.decodeFromString<Map<String, Int>>(text) }.getOrNull()
