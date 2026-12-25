package com.mena97villalobos.theframer.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.toMutableStateList
import com.mena97villalobos.theframer.fit.catchingFailure
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val routeJson = Json { ignoreUnknownKeys = true }

/**
 * An open screen. [id] is its own for as long as the app runs, so what a screen saves is never handed to another one of
 * the same kind that is opened in its place.
 */
@Serializable
internal data class OpenRoute(val id: Int, val route: Route)

/** The open screens, the one on screen last. Home is the first and stays. */
@Stable
internal class RouteStack(open: List<OpenRoute> = emptyList()) {
    private val mutableOpen = open.ifEmpty { listOf(OpenRoute(id = 0, Route.Home)) }.toMutableStateList()
    private var nextId = mutableOpen.maxOf { it.id } + 1

    val open: List<OpenRoute> get() = mutableOpen

    /** The screen the user sees. */
    val top: OpenRoute get() = mutableOpen.last()

    val canPop: Boolean get() = mutableOpen.size > 1

    fun push(route: Route) {
        mutableOpen.add(OpenRoute(nextId++, route))
    }

    /** Closes the screen on top and returns it; null when it is the only one. */
    fun pop(): OpenRoute? = if (canPop) mutableOpen.removeAt(mutableOpen.lastIndex) else null
}

internal fun encodeRoutes(open: List<OpenRoute>): List<String> = open.map { routeJson.encodeToString(it) }

/**
 * The screens in [saved], leaving out those this version cannot read: Android also hands back what the version before
 * an update saved, and a screen that is lost is better than an app that does not start.
 */
internal fun decodeRoutes(saved: List<String>): List<OpenRoute> =
    saved.mapNotNull { text -> catchingFailure { routeJson.decodeFromString<OpenRoute>(text) }.getOrNull() }

/** Saves the back stack as JSON strings, which a Bundle holds. */
internal val RouteStackSaver: Saver<RouteStack, Any> = Saver(
    save = { stack -> ArrayList(encodeRoutes(stack.open)) },
    restore = { saved -> RouteStack(decodeRoutes((saved as List<*>).map { it as String })) },
)
