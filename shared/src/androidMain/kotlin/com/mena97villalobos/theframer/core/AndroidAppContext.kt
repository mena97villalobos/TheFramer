package com.mena97villalobos.theframer.core

import android.content.Context

/** The application context, set once by MainActivity, for the androidMain actuals that need one. */
object AndroidAppContext {
    private var context: Context? = null

    fun init(context: Context) {
        this.context = context.applicationContext
    }

    fun get(): Context = checkNotNull(context) { "AndroidAppContext.init was not called" }
}
