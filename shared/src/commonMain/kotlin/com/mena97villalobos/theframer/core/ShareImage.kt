package com.mena97villalobos.theframer.core

import androidx.compose.runtime.Composable

/**
 * Returns a function that offers an exported JPEG, called [title][ExportedImage.credit] where the system shows a name,
 * to the phone's other apps.
 */
@Composable
internal expect fun rememberShareImage(): (image: ExportedImage, title: String) -> Unit
