package com.mena97villalobos.theframer.tv

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** The Android 17 local network permission; the manifest must declare it for the prompt to appear. */
private const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
private const val LOCAL_NETWORK_PROTECTION_SDK = 37

private class PendingRequest {
    var onGranted: (() -> Unit)? = null
    var onDenied: (() -> Unit)? = null
}

/** Whether Android lets the app reach the local network right now. */
internal fun Context.hasLocalNetworkAccess(): Boolean =
    Build.VERSION.SDK_INT < LOCAL_NETWORK_PROTECTION_SDK ||
        checkSelfPermission(ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

@Composable
internal actual fun rememberLocalNetworkAccess(): LocalNetworkAccess {
    val context = LocalContext.current
    val pending = remember { PendingRequest() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val next = if (granted) pending.onGranted else pending.onDenied
        pending.onGranted = null
        pending.onDenied = null
        next?.invoke()
    }
    return remember(context, launcher) {
        object : LocalNetworkAccess {
            override val granted: Boolean get() = context.hasLocalNetworkAccess()

            override fun runWithAccess(onDenied: () -> Unit, block: () -> Unit) {
                if (context.hasLocalNetworkAccess()) {
                    block()
                } else {
                    pending.onGranted = block
                    pending.onDenied = onDenied
                    launcher.launch(ACCESS_LOCAL_NETWORK)
                }
            }
        }
    }
}
