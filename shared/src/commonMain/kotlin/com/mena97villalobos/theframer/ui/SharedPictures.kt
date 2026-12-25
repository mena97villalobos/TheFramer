package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.component.LoadingSpinner
import com.mena97villalobos.designsystem.overlay.ModalDialog
import com.mena97villalobos.designsystem.tokens.DesignIconSize
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.core.ShareInbox
import com.mena97villalobos.theframer.core.SharedPicture
import com.mena97villalobos.theframer.core.shareInbox
import kotlinx.coroutines.delay

/** A picture from the phone is copied in well under this; only a slower one gets a dialog, so nothing flashes. */
private const val QUIET_MILLIS = 400L

/** Hands each picture another app shares to [onOpen] once, and says what cannot be opened through [onRefuse]. */
@Composable
internal fun SharedPictures(
    onOpen: (ImageSource) -> Unit,
    onRefuse: (String) -> Unit,
    inbox: ShareInbox = shareInbox,
) {
    val latest by inbox.latest.collectAsState()
    val open by rememberUpdatedState(onOpen)
    val refuse by rememberUpdatedState(onRefuse)
    LaunchedEffect(inbox, latest) {
        when (val shared = latest) {
            is SharedPicture.Arrived -> {
                inbox.clear()
                open(shared.source)
            }

            is SharedPicture.Refused -> {
                inbox.clear()
                refuse(shared.reason)
            }

            SharedPicture.Arriving, null -> Unit
        }
    }
    if (latest == SharedPicture.Arriving) ArrivingPicture(onCancel = inbox::clear)
}

@Composable
private fun ArrivingPicture(onCancel: () -> Unit) {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(QUIET_MILLIS)
        slow = true
    }
    if (slow) {
        ModalDialog(title = "Opening the picture", onDismiss = onCancel, dismissLabel = "Cancel") {
            Box(Modifier.fillMaxWidth().padding(DesignSpace.s16), contentAlignment = Alignment.Center) {
                LoadingSpinner(contentDescription = null, size = DesignIconSize.bar)
            }
        }
    }
}
