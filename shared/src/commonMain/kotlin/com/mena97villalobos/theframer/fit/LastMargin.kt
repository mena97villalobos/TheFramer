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

/** Antique is the colour Samsung's own app offers first. */
private val FirstMargin = FrameMargin(MarginWidth.Medium, MarginColour.Antique)

/**
 * The margin that was chosen last, kept in [store]: the pictures of a series often get the same one. A new picture
 * still opens without a margin; this is only what the first tap gives it.
 */
@Stable
class LastMargin internal constructor(private val store: TextStore, private val scope: CoroutineScope) {
    private val lock = Mutex()
    private var isChosen = false

    /** The last margin, or the first one to offer until something was chosen. */
    internal var margin: FrameMargin by mutableStateOf(FirstMargin)
        private set

    init {
        scope.launch {
            val stored = lock.withLock { store.read() }?.let(::decodeMargin)
            // What was chosen while the file was being read is newer.
            if (stored != null && !isChosen) margin = stored
        }
    }

    /** Keeps [chosen] as the last margin. */
    internal fun keep(chosen: FrameMargin) {
        isChosen = true
        margin = chosen
        // One write after another, and each with the newest: the store does not say what comes of two at once.
        scope.launch { lock.withLock { catchingFailure { store.write(Json.encodeToString(margin)) } } }
    }

    /**
     * Keeps the margin a picture [gets], or the one it [had] when that is taken off: "No margin" and back gives what
     * there was, also to a picture that came with a margin of its own.
     */
    internal fun keep(gets: FrameMargin?, had: FrameMargin?) {
        (gets ?: had)?.let(::keep)
    }
}

/** The margin in [text]; null when it has a width or a colour this version does not know. */
private fun decodeMargin(text: String): FrameMargin? =
    catchingFailure { Json.decodeFromString<FrameMargin>(text) }.getOrNull()
