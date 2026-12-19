package com.mena97villalobos.theframer.tv

import android.util.Log

private const val TAG = "TheFramerTv"

// Host tests run without the Android framework, where Log throws; a lost log line is fine there.
internal actual fun writeTvLog(message: String) {
    runCatching { Log.w(TAG, message) }
}
