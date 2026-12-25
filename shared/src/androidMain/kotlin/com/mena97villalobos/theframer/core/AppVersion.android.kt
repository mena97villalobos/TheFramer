package com.mena97villalobos.theframer.core

internal actual fun appVersionName(): String {
    val context = AndroidAppContext.get()
    return context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
}
