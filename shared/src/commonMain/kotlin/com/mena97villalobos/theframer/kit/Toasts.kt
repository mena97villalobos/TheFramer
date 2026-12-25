package com.mena97villalobos.theframer.kit

import androidx.compose.runtime.Stable
import com.mena97villalobos.designsystem.overlay.ToastDuration
import com.mena97villalobos.designsystem.overlay.ToastHostState
import com.mena97villalobos.designsystem.overlay.ToastResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Short messages at the bottom of the screen that outlive the screen that sent them. */
@Stable
internal class Toasts(private val scope: CoroutineScope) {
    /** What the app's one toast host draws. */
    val host = ToastHostState()

    /** Shows [message]; with an [actionLabel] it stays longer and runs [onAction] when tapped. */
    fun show(message: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
        scope.launch {
            val duration = if (actionLabel == null) ToastDuration.short else ToastDuration.long
            if (host.show(message, actionLabel, duration) == ToastResult.ActionPerformed) onAction()
        }
    }
}
