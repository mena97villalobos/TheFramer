package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.FrameTvException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile

/** What work may do to get a connection: open one as [connect] says, unless that was called off [since] it asked. */
internal class ConnectPermit(val connect: ConnectMode?, val since: Int)

/**
 * The attempts to connect, one at a time. Whoever sees one can call it off, also when somebody else asked for it: the
 * TV's screen shows the attempt of a send whose sheet was closed.
 */
internal class ConnectAttempts {
    @Volatile
    private var running: Job? = null

    /** How often connecting was called off. What was asked for before the last time opens no connection any more. */
    @Volatile
    private var callOffs = 0

    /** For work that asks for a connection now, to use when its turn comes. */
    fun permit(connect: ConnectMode?) = ConnectPermit(connect, callOffs)

    /** Ends the attempt that is running, and keeps what waits its turn from starting another. */
    fun callOff() {
        callOffs++
        running?.cancel()
    }

    /**
     * Runs [open] in a job of its own. When it is called off, the answer is [FrameTvException.CalledOff]. By then, and
     * when the caller itself is cancelled, [onStop] has cleaned up after it.
     */
    suspend fun <T> run(
        permit: ConnectPermit,
        onStop: suspend () -> Unit,
        open: suspend () -> Result<T>,
    ): Result<T> = coroutineScope {
        val job = async(start = CoroutineStart.LAZY) { open() }
        running = job
        // Looked at once the job can be seen, so that a call-off in between is caught here or there.
        if (permit.since != callOffs) job.cancel()
        try {
            job.await()
        } catch (_: CancellationException) {
            withContext(NonCancellable) {
                job.join()
                onStop()
            }
            currentCoroutineContext().ensureActive()
            Result.failure(FrameTvException.CalledOff())
        }
    }
}
