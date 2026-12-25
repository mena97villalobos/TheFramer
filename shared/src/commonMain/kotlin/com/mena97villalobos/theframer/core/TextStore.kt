package com.mena97villalobos.theframer.core

/** One small text file the app keeps for itself, across launches. */
internal interface TextStore {
    /** What was written last, or null when nothing was, or it cannot be read. */
    suspend fun read(): String?

    /** Replaces the content; a write that is cut off leaves the previous content in place. */
    suspend fun write(text: String)
}

/** The app's private store called [name]. */
internal expect fun createTextStore(name: String): TextStore
