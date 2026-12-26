package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.currentArtwork
import com.mena97villalobos.theframer.tv.protocol.isArtModeOn
import com.mena97villalobos.theframer.tv.protocol.setArtMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Whether the TV shows art, and what. */
internal data class TvArtModeState(
    /** Null until the TV said so, and for one that does not. */
    val isOn: Boolean? = null,
    /** The id of the picture art mode shows, or shows next while it is off; null when the TV does not say. */
    val current: String? = null,
    /** Whether the TV is being switched. */
    val switching: Boolean = false,
    val notice: TvNotice? = null,
) {
    /** The id of the picture on the screen now. */
    val showing: String? get() = current.takeIf { isOn == true }
}

/** Art mode: whether it is on, which picture it shows, and switching it. The TV changes both without telling. */
internal class TvArtModeController(private val access: TvSessionAccess, private val scope: CoroutineScope) {
    private val mutableState = MutableStateFlow(TvArtModeState())

    /** Art mode as the TV last reported it. */
    val state: StateFlow<TvArtModeState> = mutableState.asStateFlow()

    /** Asks the TV how it stands. */
    fun load() {
        scope.launch {
            val now = access.withSession { it.session.isArtModeOn() to it.session.currentArtwork() }?.getOrNull()
            // While it is being switched, what comes of that is newer.
            if (now != null) {
                mutableState.update { if (it.switching) it else it.copy(isOn = now.first, current = now.second) }
            }
        }
    }

    /** Turns art mode [on] or off. */
    fun switch(on: Boolean) {
        if (mutableState.value.switching) return
        mutableState.update { it.copy(switching = true, notice = null) }
        scope.launch {
            val result = access.withSession { it.session.setArtMode(on) to it.session.currentArtwork() }
            val now = result?.getOrNull()
            val error = result?.exceptionOrNull()
            val notice = when {
                error != null -> TvNotice(error.userMessage(), NoticeTone.Failed)
                now == null || now.first == on -> null
                else -> TvNotice("The TV did not switch. Try again in a moment.", NoticeTone.Unsure)
            }
            mutableState.update {
                TvArtModeState(isOn = now?.first ?: it.isOn, current = now?.second ?: it.current, notice = notice)
            }
        }
    }

    /** What the TV said when the connection opened. */
    fun onConnected(artMode: String?) =
        mutableState.update { it.copy(isOn = artMode?.let { value -> value.equals("on", ignoreCase = true) }) }

    /** Forgets everything; the TV was forgotten, or another one took its place. */
    fun reset() {
        mutableState.value = TvArtModeState()
    }
}
