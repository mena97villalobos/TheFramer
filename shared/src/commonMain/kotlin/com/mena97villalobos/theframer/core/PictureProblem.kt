package com.mena97villalobos.theframer.core

/** A picture could not be opened, exported or saved; [message] is a whole sentence for the user. */
class PictureProblem(override val message: String, cause: Throwable? = null) : Exception(message, cause)
