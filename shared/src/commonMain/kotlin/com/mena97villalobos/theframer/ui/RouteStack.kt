package com.mena97villalobos.theframer.ui

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import kotlinx.serialization.json.Json

private val routeJson = Json { ignoreUnknownKeys = true }

internal fun encodeRoutes(routes: List<Route>): List<String> = routes.map {
    routeJson.encodeToString(Route.serializer(), it)
}

internal fun decodeRoutes(saved: List<String>): List<Route> =
    saved.map { routeJson.decodeFromString(Route.serializer(), it) }.ifEmpty { listOf(Route.Home) }

internal fun newRouteStack(): SnapshotStateList<Route> = mutableStateListOf(Route.Home)

/** Saves the back stack as JSON strings, which a Bundle holds. */
internal val RouteStackSaver: Saver<SnapshotStateList<Route>, Any> = Saver(
    save = { stack -> ArrayList(encodeRoutes(stack)) },
    restore = { saved -> decodeRoutes((saved as List<*>).map { it as String }).toMutableStateList() },
)
