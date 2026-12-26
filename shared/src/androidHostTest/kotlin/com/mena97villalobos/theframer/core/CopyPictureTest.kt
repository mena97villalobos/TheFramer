package com.mena97villalobos.theframer.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val GIVE_UP_MILLIS = 10_000L

class CopyPictureTest {
    private val dir: File = createTempDirectory("shared").toFile()
    private val picture = ByteArray(100_000) { it.toByte() }

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun theCopyHasEveryByte() = runBlocking {
        val copy = copyPicture(dir, open = { picture.inputStream() }, isPicture = { true })
        assertContentEquals(picture, copy.readBytes())
    }

    @Test
    fun givingUpStopsTheCopyAndLeavesNoFile() = runBlocking<Unit> {
        val started = CompletableDeferred<Unit>()
        // A picture that never ends: only looking at the cancellation while copying gets out of it.
        val endless = object : InputStream() {
            override fun read(): Int = 0

            override fun read(target: ByteArray, offset: Int, length: Int): Int = length.also { started.complete(Unit) }
        }
        val job = launch(Dispatchers.IO) { copyPicture(dir, open = { endless }, isPicture = { true }) }
        started.await()
        withTimeout(GIVE_UP_MILLIS) { job.cancelAndJoin() }
        assertEquals(emptyList(), dir.list().orEmpty().toList())
    }

    @Test
    fun aPictureLargerThanTheLimitLeavesNoFile() = runBlocking<Unit> {
        val problem = assertFailsWith<PictureProblem> {
            copyPicture(dir, open = { picture.inputStream() }, maxBytes = picture.size - 1L, isPicture = { true })
        }
        assertEquals("This picture is too large for the phone to open.", problem.message)
        assertEquals(emptyList(), dir.list().orEmpty().toList())
    }

    @Test
    fun whatIsNoPictureAndWhatBreaksOffLeavesNoFile() = runBlocking<Unit> {
        val problem = assertFailsWith<PictureProblem> {
            copyPicture(dir, open = { picture.inputStream() }, isPicture = { false })
        }
        assertEquals("TheFramer can only open pictures.", problem.message)
        val broken = object : InputStream() {
            override fun read(): Int = throw IOException("Connection reset")
        }
        assertFailsWith<IOException> { copyPicture(dir, open = { broken }, isPicture = { true }) }
        assertFailsWith<IllegalStateException> { copyPicture(dir, open = { null }, isPicture = { true }) }
        assertEquals(emptyList(), dir.list().orEmpty().toList())
    }
}
