package com.mena97villalobos.theframer.core

import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private const val STORE_DIR = "stores"

private class AtomicFileStore(file: File) : TextStore {
    private val atomic = AtomicFile(file)

    override suspend fun read(): String? = withContext(Dispatchers.IO) {
        try {
            atomic.readFully().decodeToString()
        } catch (_: IOException) {
            // Missing on the first launch; unreadable counts as empty.
            null
        }
    }

    override suspend fun write(text: String) = withContext(Dispatchers.IO) {
        val output = atomic.startWrite()
        try {
            output.write(text.encodeToByteArray())
            atomic.finishWrite(output)
        } catch (failure: IOException) {
            atomic.failWrite(output)
            throw failure
        }
    }
}

internal actual fun createTextStore(name: String): TextStore {
    val dir = File(AndroidAppContext.get().filesDir, STORE_DIR).apply { mkdirs() }
    return AtomicFileStore(File(dir, "$name.json"))
}
