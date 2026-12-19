package com.mena97villalobos.theframer.tv

private val TOKEN_IN_URL = Regex("token=[^&\\s\"]+")
private const val MAX_CAUSES = 5

/** Writes a TV failure to the platform log (tag `TheFramerTv` on Android). */
internal fun logTvFailure(what: String, error: Throwable) = writeTvLog(describeTvFailure(what, error))

/** One line: [what], then the error chain, with any pairing token blanked out. */
internal fun describeTvFailure(what: String, error: Throwable): String {
    // guardNetwork keeps the I/O error as a suppressed exception, so follow those as well as causes.
    val chain = generateSequence(error) { it.cause ?: it.suppressedExceptions.firstOrNull() }
        .take(MAX_CAUSES)
        .joinToString(" <- ") { "${it::class.simpleName}: ${it.message.orEmpty()}" }
    return "$what: ${chain.replace(TOKEN_IN_URL, "token=REDACTED")}"
}

internal expect fun writeTvLog(message: String)
