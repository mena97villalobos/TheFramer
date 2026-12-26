package com.mena97villalobos.theframer.core

/** The largest file taken in, from a museum or another app. The largest original seen at a source has about 60 MB. */
internal const val MAX_PICTURE_BYTES = 200L * 1024 * 1024

/** A picture could not be opened, exported or saved; [message] is a whole sentence for the user. */
class PictureProblem(override val message: String, cause: Throwable? = null) : Exception(message, cause)
