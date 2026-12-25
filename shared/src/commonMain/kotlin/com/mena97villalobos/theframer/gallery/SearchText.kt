package com.mena97villalobos.theframer.gallery

/**
 * [text] as a search compares it: [folded], and with a space for everything that is no letter or digit, also before
 * and after it. So " sea " is in "Sea, near Skagen" and not in "Chelsea". Apostrophes go without leaving a space,
 * because few people type them: "Bird's-eye" is " birds eye ".
 */
internal fun searchText(text: String): String = buildString(text.length + 2) {
    append(' ')
    for (char in folded(text)) {
        when {
            char == '\'' || char == '’' -> Unit
            char.isLetterOrDigit() -> append(char)
            else -> append(' ')
        }
    }
    append(' ')
}

/** The words of [text], as [searchText] writes them. */
internal fun searchWords(text: String): List<String> = searchText(text).split(' ').filter { it.isNotEmpty() }
