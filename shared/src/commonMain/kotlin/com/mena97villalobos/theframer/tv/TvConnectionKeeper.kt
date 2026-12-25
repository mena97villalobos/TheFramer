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
     * again, once, and [work] runs again from its start, so it has to be safe to repeat. When connecting is called off
     * meanwhile, the answer is [FrameTvException.CalledOff].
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
    private val attempts = ConnectAttempts()

    @Volatile
    private var current: TvConnection? = null

    /** Connects to [target] in place of whatever is open. */
    suspend fun open(target: TvTarget, mode: ConnectMode): Result<TvConnection> {
        val permit = attempts.permit(mode)
        return lock.withLock { replace(permit, target.host) { connector.open(target, mode, it) } }
    }

    /** Ends the attempt to connect, whoever asked for it; see [ConnectAttempts.callOff]. */
    fun callOff() = attempts.callOff()

    /** Ends the connection, if there is one, and with it whatever is using it or waits for one. */
    suspend fun disconnect() {
        // Before the lock, which work under way holds until it is done: this is what ends it.
        attempts.callOff()
        current?.session?.close()
        lock.withLock { drop(ConnectionState.Disconnected) }
    }

    override suspend fun <T> withSession(connect: ConnectMode?, work: suspend (TvConnection) -> T): Result<T>? {
        val permit = attempts.permit(connect)
        return lock.withLock {
            ready(permit)?.fold(
                onSuccess = { connection -> perform(connection, permit, work) },
                onFailure = { Result.failure(it) },
            )
        }
    }

    private suspend fun <T> perform(
        connection: TvConnection,
        permit: ConnectPermit,
        work: suspend (TvConnection) -> T,
    ): Result<T> {
        val result = connection.perform(work)
        val error = result.exceptionOrNull()
        return if (error == null || !connection.isGone(error)) {
            result
        } else {
            reopen(connection, permit).fold(
                onSuccess = { again -> again.perform(work) },
                onFailure = { Result.failure(it) },
            )
        }
    }

    /** The connection to work on: the open one when it is alive, or else a new one. */
    private suspend fun ready(permit: ConnectPermit): Result<TvConnection>? {
        val open = current
        return when {
            open == null -> permit.connect?.let { connectLast(it, permit) }
            open.session.isStale && !open.session.isAnswering() -> reopen(open, permit)
            else -> Result.success(open)
        }
    }

    private suspend fun connectLast(mode: ConnectMode, permit: ConnectPermit): Result<TvConnection>? {
        val allowed = platform.tokens.lastTv()?.takeIf { mode == ConnectMode.Asked || platform.mayConnectAlone(it) }
        return allowed?.let { last -> replace(permit, last.host) { connector.openKnown(last, mode, it) } }
    }

    /** Opens [dead] again. For work that may not connect, a failure is a dropped connection, to be repaired by hand. */
    private suspend fun reopen(dead: TvConnection, permit: ConnectPermit): Result<TvConnection> {
        val mode = permit.connect ?: ConnectMode.Quiet
        val result = replace(permit, dead.tv.host) { connector.open(dead.tv.toTarget(), mode, it) }
        val lost = permit.connect == null && result.isFailure
        return if (lost) Result.failure(FrameTvException.ConnectionLost()) else result
    }

    /**
     * Opens a connection to the TV at [host] in place of whatever is open. Until the end of it, whatever it takes, the
     * state is Connecting: a screen that said "try again" earlier would not be heard.
     */
    private suspend fun replace(
        permit: ConnectPermit,
        host: String,
        open: suspend (onWait: (needsAllow: Boolean) -> Unit) -> TvConnection,
    ): Result<TvConnection> {
        current?.session?.close()
        current = null
        val result = attempts.run(permit, onStop = { drop(ConnectionState.Disconnected) }) {
            attempt { open { needsAllow -> report(ConnectionState.Connecting(host, needsAllow)) } }.onSuccess(::keep)
        }
        val error = result.exceptionOrNull()
        if (error != null && error !is FrameTvException.CalledOff) {
            logTvFailure("Connecting to the TV failed", error)
            report(permit.connect?.let { error.toState(host, it) } ?: ConnectionState.Dropped(host))
        }
        return result
    }

    /** Lets go of the connection, if there is one, and reports [state]. */
    private suspend fun drop(state: ConnectionState) {
        current?.session?.close()
        current = null
        report(state)
    }

    /** Takes [opened] as the connection, and watches for its end. */
    private fun keep(opened: TvConnection) {
        current = opened
        report(ConnectionState.Connected(opened.tv, opened.info, opened.apiVersion, opened.artMode))
        scope.launch {
            opened.session.awaitEnd()
            // Work under way holds the lock and repairs the connection itself; then this one is not current any more.
            lock.withLock { if (current === opened) drop(ConnectionState.Dropped(opened.tv.host)) }
        }
    }
}

/** Whether [error] means that nobody is at the other end any more. */
private suspend fun TvConnection.isGone(error: Throwable): Boolean = when (error) {
    is FrameTvException.ConnectionLost -> true
    is FrameTvException.NoReply, is FrameTvException.TransferFailed -> !session.isAnswering()
    else -> false
}

/** Does [work] over this connection. The log is the only place that keeps why it failed in the TV's own words. */
private suspend fun <T> TvConnection.perform(work: suspend (TvConnection) -> T): Result<T> =
    attempt { work(this) }.onFailure { logTvFailure("Asking the TV failed", it) }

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

private fun Throwable.toState(host: String, mode: ConnectMode) =
    ConnectionState.Failed(host, toProblem(), userMessage(), mode)

private fun Throwable.toProblem(): ConnectProblem = when {
    this is FrameTvException.Unreachable -> ConnectProblem.NotFound
    this is FrameTvException.OtherDevice -> ConnectProblem.Moved
    meansNotPaired() -> ConnectProblem.NotPaired
    else -> ConnectProblem.Other
}
