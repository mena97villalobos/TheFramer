package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.ArtLookSetting
import com.mena97villalobos.theframer.tv.protocol.ArtLookValue
import com.mena97villalobos.theframer.tv.protocol.artLook
import com.mena97villalobos.theframer.tv.protocol.setArtLook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How bright and in what tone the TV shows art: the [settings] it has, and what came of the last change. */
internal data class TvLookState(
    val settings: Map<ArtLookSetting, ArtLookValue> = emptyMap(),
    val notice: TvNotice? = null,
)

/** Brightness and colour tone of art mode. A TV that has neither, or does not answer, simply has no settings here. */
internal class TvLookController(private val access: TvSessionAccess, private val scope: CoroutineScope) {
    private val mutableState = MutableStateFlow(TvLookState())
    private var setting: Job? = null

    /** The settings and where they stand. */
    val state: StateFlow<TvLookState> = mutableState.asStateFlow()

    /** Asks the TV for its settings. */
    fun load() {
        scope.launch {
            val settings = access.withSession { it.session.artLook() }?.getOrNull().orEmpty()
            mutableState.value = TvLookState(settings)
        }
    }

    /** Moves [which] to [value] on this phone; [apply] sends it. */
    fun move(which: ArtLookSetting, value: Int) = mutableState.update { state ->
        val before = state.settings[which] ?: return@update state
        TvLookState(state.settings + (which to before.copy(value = value.coerceIn(before.range))))
    }

    /** Sends [which] to the TV as it stands here, then reads back what the TV made of it. */
    fun apply(which: ArtLookSetting) {
        val wanted = mutableState.value.settings[which]?.value ?: return
        setting?.cancel()
        setting = scope.launch {
            val result = access.withSession { connection ->
                connection.session.setArtLook(which, wanted)
                connection.session.artLook()
            }
            val now = result?.getOrNull()
            val notice = when {
                result == null -> null
                result.isFailure -> TvNotice(result.exceptionOrNull()?.userMessage().orEmpty(), NoticeTone.Failed)
                now?.get(which)?.value == wanted -> null
                else -> TvNotice("The TV did not take that setting.", NoticeTone.Unsure)
            }
            mutableState.update { TvLookState(now?.ifEmpty { null } ?: it.settings, notice) }
        }
    }

    /** Forgets everything; the TV was forgotten, or another one took its place. */
    fun reset() {
        setting?.cancel()
        mutableState.value = TvLookState()
    }
}
