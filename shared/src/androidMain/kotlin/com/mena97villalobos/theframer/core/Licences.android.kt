package com.mena97villalobos.theframer.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal actual suspend fun readLicence(licence: Licence): String = withContext(Dispatchers.IO) {
    AndroidAppContext.get().assets.open("licences/${licence.file}").use { it.readBytes().decodeToString() }
}
