package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.FrameTvException
import com.mena97villalobos.theframer.tv.protocol.isAnswering
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile

/** The open connection, for everything that asks the TV for something: one piece of work at a time. */
internal interface TvSessionAccess {
    /**
     * Runs [work] on the connection while nothing else uses it. Without a connection, [connect] says how to open one
     * to the TV used last; with neither, the answer is null. When the connection turns out to be dead it is opened
     * again, once, and [work] runs again from its start, so it has to be safe to repeat.
     */
    suspend fun <T> withSession(connect: ConnectMode? = null, work: suspend (TvConnection) -> T): Result<T>?
}

/**
 * Keeps the app's one connection to the TV: opens it, notices when it ends, and revives it when it died in silence. A
 * TV that loses its power or its Wi-Fi closes nothing, so after half a minute without a word it is asked first whether
 * it is still there. [report] hears each change.
 */
internal class TvConnectionKeeper(
    private val connector: TvConnector,
    private val platform: TvPlatform,
    private val scope: CoroutineScope,
    private val report: (ConnectionState) -> Unit,
) : TvSessionAccess {
    private val lock = Mutex()

    @Volatile
    private var current: TvConnection? = null

    /** The connection that was ended on purpose: work that runs into its end must not open it again. */
    @Volatile
    private var givenUp: TvConnection? = null

    /** Connects to [target] in place of whatever is open. */
    suspend fun open(target: TvTarget, mode: ConnectMode) = lock.withLock { replace(target, mode) }

    /** Connects to the TV used last, unless it is connected and answering. Null when there is no such TV. */
    suspend fun openLast(mode: ConnectMode): Result<TvConnection>? = lock.withLock { ready(mode) }

    /** Ends the connection, if there is one, and with it whatever is using it. */
    suspend fun disconnect() {
        // Before the lock, which work under way holds until it is done: closing its channel is what ends it.
        givenUp = current
        givenUp?.session?.close()
        lock.withLock {
            current?.session?.close()
            current = null
            report(ConnectionState.Disconnected)
        }
    }

    override suspend fun <T> withSession(connect: ConnectMode?, work: suspend (TvConnection) -> T): Result<T>? =
        lock.withLock {
            ready(connect)?.fold(
                onSuccess = { connection -> perform(connection, connect, work) },
                onFailure = { Result.failure(it) },
            )
        }

    private suspend fun <T> perform(
        connection: TvConnection,
        connect: ConnectMode?,
        work: suspend (TvConnection) -> T,
    ): Result<T> {
        val result = attempt { work(connection) }
        val error = result.exceptionOrNull()
        return if (error == null || connection === givenUp || !connection.isGone(error)) {
            result
        } else {
            reopen(connection, connect).fold(
                onSuccess = { again -> attempt { work(again) } },
                onFailure = { Result.failure(it) },
            )
        }
    }

    /** The connection to work on: the open one when it is alive, or else a new one. */
    private suspend fun ready(connect: ConnectMode?): Result<TvConnection>? {
        val open = current
        return when {
            open == null -> connect?.let { connectLast(it) }
            open.session.isStale && !open.session.isAnswering() -> reopen(open, connect)
            else -> Result.success(open)
        }
    }

    /** Whether [error] means that nobody is at the other end any more. */
    private suspend fun TvConnection.isGone(error: Throwable): Boolean = when (error) {
        is FrameTvException.ConnectionLost -> true
        is FrameTvException.NoReply, is FrameTvException.TransferFailed -> !session.isAnswering()
        else -> false
    }

    private suspend fun connectLast(mode: ConnectMode): Result<TvConnection>? {
        val last = platform.tokens.lastTv()?.takeIf { mode == ConnectMode.Asked || platform.mayConnectAlone(it) }
            ?: return null
        val target = last.toTarget()
        val result = replace(target, mode)
        // A TV that moved to another address keeps its id. Debug builds never search: that would leave the emulator.
        val away = result.exceptionOrNull().let {
            it is FrameTvException.Unreachable ||
                it is FrameTvException.OtherDevice
        }
        val search = away && target.expectedKey != null && !platform.isDebugBuild
        val moved = if (search) connector.findAgain(last) else null
        return if (moved == null) result else replace(target.copy(host = moved), mode)
    }

    /** Opens [dead] again. Without [connect] a failure is a dropped connection, which the screen offers to repair. */
    private suspend fun reopen(dead: TvConnection, connect: ConnectMode?): Result<TvConnection> {
        val result = replace(dead.tv.toTarget(), connect ?: ConnectMode.Quiet)
        return if (connect == null && result.isFailure) {
            report(ConnectionState.Dropped(dead.tv.host))
            Result.failure(FrameTvException.ConnectionLost())
        } else {
            result
        }
    }

    private suspend fun replace(target: TvTarget, mode: ConnectMode): Result<TvConnection> {
        val before = current
        current = null
        before?.session?.close()
        val result = try {
            attempt {
                connector.open(target, mode) { needsAllow ->
                    report(ConnectionState.Connecting(target.host, needsAllow))
                }
            }
        } catch (e: CancellationException) {
            report(ConnectionState.Disconnected)
            throw e
        }
        result.onSuccess(::keep).onFailure { error ->
            logTvFailure("Connecting to the TV failed", error)
            report(ConnectionState.Failed(target.host, error.toProblem(), error.userMessage(), mode))
        }
        return result
    }

    /** Takes [opened] as the connection, and watches for its end. */
    private fun keep(opened: TvConnection) {
        current = opened
        report(ConnectionState.Connected(opened.tv, opened.info, opened.apiVersion, opened.artMode))
        scope.launch {
            opened.session.awaitEnd()
            // Work under way holds the lock and repairs the connection itself; then this one is not current any more.
            lock.withLock {
                if (current === opened) {
                    current = null
                    report(ConnectionState.Dropped(opened.tv.host))
                }
            }
        }
    }
}

/**
 * What came of [work]. A cancellation passes on when it is the caller's. Ktor ends broken connections with one of its
 * own, and passing that on would end the caller without a word.
 */
private suspend fun <T> attempt(work: suspend () -> T): Result<T> = try {
    Result.success(work())
} catch (e: Exception) {
    currentCoroutineContext().ensureActive()
    Result.failure(if (e is CancellationException) FrameTvException.ConnectionLost() else e)
}

/**
 * Whether the app may look for [tv] without being asked: not past the phone's permission, and in a debug build only
 * for the fake TV.
 */
internal fun TvPlatform.mayReachAlone(tv: RememberedTv): Boolean = localNetworkGranted && (!isDebugBuild || tv.plain)

/** Whether it may connect too: only to a TV that knows this phone, so that no prompt appears on it unasked. */
internal fun TvPlatform.mayConnectAlone(tv: RememberedTv): Boolean =
    mayReachAlone(tv) && tokens.token(tv.tvKey) != null

/**
 * The id that tells this TV from any other device, or null when there is none to go by: a TV without an id is stored
 * under its address, and the fake TV, the only plain one, has a new id each time it starts.
 */
internal val RememberedTv.lastingKey: String? get() = tvKey.takeIf { it != host && !plain }

/** This TV and no other. */
private fun RememberedTv.toTarget() = TvTarget(host, plain, expectedKey = lastingKey)

private fun Throwable.toProblem(): ConnectProblem = when {
    this is FrameTvException.Unreachable -> ConnectProblem.NotFound
    this is FrameTvException.OtherDevice -> ConnectProblem.Moved
    meansNotPaired() -> ConnectProblem.NotPaired
    else -> ConnectProblem.Other
}
