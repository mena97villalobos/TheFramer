package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.ArtLookSetting
import com.mena97villalobos.theframer.tv.protocol.ArtSession
import com.mena97villalobos.theframer.tv.protocol.ArtSettings
import com.mena97villalobos.theframer.tv.protocol.artSettings
import com.mena97villalobos.theframer.tv.protocol.setArtLook
import com.mena97villalobos.theframer.tv.protocol.setRoomLight
import com.mena97villalobos.theframer.tv.protocol.setSleepTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How the TV shows art and when it stops: the [settings] it has, and what came of the last change. */
internal data class TvLookState(val settings: ArtSettings = ArtSettings(), val notice: TvNotice? = null)

/** The settings of art mode. A TV that has none, or does not answer, simply has no settings here. */
internal class TvLookController(private val access: TvSessionAccess, private val scope: CoroutineScope) {
    private val mutableState = MutableStateFlow(TvLookState())
    private var setting: Job? = null

    /** The settings and where they stand. */
    val state: StateFlow<TvLookState> = mutableState.asStateFlow()

    /** Asks the TV for its settings. */
    fun load() {
        scope.launch {
            val settings = access.withSession { it.session.artSettings() }?.getOrNull()
            mutableState.value = TvLookState(settings ?: ArtSettings())
        }
    }

    /** Moves [which] to [value] on this phone; [apply] sends it. */
    fun move(which: ArtLookSetting, value: Int) = mutableState.update { state ->
        val before = state.settings.look[which] ?: return@update state
        val moved = which to before.copy(value = value.coerceIn(before.range))
        TvLookState(state.settings.copy(look = state.settings.look + moved))
    }

    /** Sends [which] to the TV as it stands here, then reads back what the TV made of it. */
    fun apply(which: ArtLookSetting) {
        val wanted = mutableState.value.settings.look[which]?.value ?: return
        send(took = { it.look[which]?.value == wanted }) { it.setArtLook(which, wanted) }
    }

    /** Turns the screen off after [minutes] without movement; null for never. */
    fun sleepAfter(minutes: Int?) {
        val timer = mutableState.value.settings.sleep ?: return
        mutableState.update { TvLookState(it.settings.copy(sleep = timer.copy(minutes = minutes))) }
        send(took = { it.sleep?.minutes == minutes }) { it.setSleepTimer(minutes) }
    }

    /** Lets the brightness [follow] the light in the room. */
    fun followRoomLight(follow: Boolean) {
        mutableState.update { TvLookState(it.settings.copy(roomLight = follow)) }
        send(took = { it.roomLight == follow }) { it.setRoomLight(follow) }
    }

    /** Sends a [change] that shows here already, then reads the settings again: whether the TV [took] it. */
    private fun send(took: (ArtSettings) -> Boolean, change: suspend (ArtSession) -> Unit) {
        setting?.cancel()
        setting = scope.launch {
            val result = access.withSession { connection ->
                change(connection.session)
                connection.session.artSettings()
            }
            val now = result?.getOrNull()
            val notice = when {
                result == null -> null
                result.isFailure -> TvNotice(result.exceptionOrNull()?.userMessage().orEmpty(), NoticeTone.Failed)
                now != null && took(now) -> null
                else -> TvNotice("The TV did not take that setting.", NoticeTone.Unsure)
            }
            mutableState.update { TvLookState(now?.takeUnless { it.isEmpty } ?: it.settings, notice) }
        }
    }

    /** Forgets everything; the TV was forgotten, or another one took its place. */
    fun reset() {
        setting?.cancel()
        mutableState.value = TvLookState()
    }
}
