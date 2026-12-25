package com.mena97villalobos.theframer.gallery

private val LAST_NAME_FIRST = Regex("""([\p{L}' .-]+), ([\p{L}' .-]+)""")

/** "Thévenin, Charles" as people read it: "Charles Thévenin". Any other name stays as it is. */
internal fun String.lastNameLast(): String =
    LAST_NAME_FIRST.matchEntire(this)?.let { "${it.groupValues[2]} ${it.groupValues[1]}" } ?: this

private val FULL_STOP = Regex("""(?<=\p{L}{2})\.$""")

/** This name without the full stop that ends it, unless that belongs to an initial. */
internal fun String.withoutFullStop(): String = replace(FULL_STOP, "")

/** The years in a library's catalogue: "1764-1838", "-1847", "1825 or 1826-", "active 1817", "approximately 1790-". */
private val LIFE_DATES = Regex(""",\s*(?:(?:active|approximately|born|died)\s+)*-?\s*\d.*$""", RegexOption.IGNORE_CASE)

/** What an initial stands for: "Beresford, G. (George)". */
private val SPELLED_OUT = Regex("""\s*\([^)]*\)""")

/** The person a library's catalogue enters as "Hall, Sidney, active 1817": "Sidney Hall". */
internal fun nameFromCatalogue(entry: String): String =
    entry.replace(SPELLED_OUT, "").replace(LIFE_DATES, "").trim().withoutFullStop().lastNameLast()
