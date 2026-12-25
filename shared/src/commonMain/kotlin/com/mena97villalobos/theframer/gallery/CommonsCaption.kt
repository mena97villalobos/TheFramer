package com.mena97villalobos.theframer.gallery

/** What to write under a picture from Commons. */
internal class CommonsCaption(val title: String, val artist: String, val date: String)

/**
 * The caption of the file called [file]. What Commons knows about it ([about], by name) is HTML that thousands of
 * people wrote in their own way: names come with their links and years, titles in several languages or as the file's
 * name, and hidden notes for machines in between.
 */
internal fun commonsCaption(file: String, about: (String) -> String, kind: GalleryKind): CommonsCaption {
    val title = title(file, about("ObjectName"))
    val artist = artist(about("Artist"))
    val made = plainHtml(about("DateTimeOriginal"))
    if (kind == GalleryKind.Photographs) {
        return CommonsCaption(title.without(artist), artist, date = YEAR.find(made)?.value.orEmpty())
    }
    // A day of our time is the photograph's or the upload's, and then the name beside it is not the painter's.
    val signed = SIGNED.matchEntire(title)?.takeIf { UPLOADED.containsMatchIn(made) }
    // Google's files name the painter all the same, and the records of maps whoever drew them.
    val namesThePhotographer = kind == GalleryKind.Paintings && GOOGLE_NAME !in file &&
        (made.startsWith(TAKEN) || UPLOADED.containsMatchIn(made))
    return when {
        signed != null -> CommonsCaption(signed.groupValues[1], signed.groupValues[2], date = "")
        namesThePhotographer -> CommonsCaption(title, NOBODY_KNOWN, date = "")
        else -> CommonsCaption(title.without(artist), artist, dateOfWork(made))
    }
}

private const val NOBODY_KNOWN = "Unknown artist"

/** "The Potato Eaters - Vincent Van Gogh": a title with two to four words that are written like a name. */
private val SIGNED = Regex("""(.+?) - (\p{Lu}[\p{L}.'-]+(?: (?:\p{Lu}[\p{L}.'-]*|van|von|de|der|den|di|la|le)){1,3})""")

/** At the start only: "1490; 2016-09-13" is the painting's year and then the scan's day. */
private val UPLOADED = Regex("""^(?:199\d|20\d\d)-\d\d-\d\d""")
private const val TAKEN = "Taken on"
private val YEAR = Regex("""\b(?:18|19|20)\d\d\b""")

/** HTML that nobody is meant to read, with what is inside it. */
private val HIDDEN = Regex(
    """<(style|script)\b[^>]*>[\s\S]*?</\1>|<(div|span)\b[^>]*display:\s*none[^>]*>[\s\S]*?</\2>""",
    RegexOption.IGNORE_CASE,
)
private val LINE_BREAK = Regex("""<br\s*/?>|</(?:p|li|div|td|tr|dd|dt)>""", RegexOption.IGNORE_CASE)
private val TAG = Regex("""<[^>]*>""")
private val ENTITY = Regex("""&(?:#(\d+)|#[xX]([0-9a-fA-F]+)|(\w+));""")
private val NAMED = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "ndash" to "–",
    "mdash" to "—", "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”", "hellip" to "…",
)
private const val HEX = 16
private val BLANKS = Regex("""[\s ​‎‏]+""")

/** The text of [html] on one line, as a reader of the page would see it. */
internal fun plainHtml(html: String): String =
    html.replace(HIDDEN, "").replace(LINE_BREAK, " ").replace(TAG, "")
        .replace(ENTITY) { entity ->
            val (decimal, hex, name) = entity.destructured
            val code = decimal.toIntOrNull() ?: hex.toIntOrNull(HEX)
            when {
                code == null -> NAMED[name] ?: entity.value

                // An emoji or another sign that takes two characters.
                code > Char.MAX_VALUE.code -> ""

                else -> Char(code).toString()
            }
        }
        .replace(BLANKS, " ").trim()

private val ENGLISH = Regex("""<(div|span|bdi)\b[^>]*\blang="en"[^>]*>([\s\S]*?)</\1>""", RegexOption.IGNORE_CASE)
private val GOOGLE_NAME = Regex(""" - Google Art Project.*$""")

/**
 * The English title when there is one. Google's files have theirs in the file's name, after the painter's, and The
 * Met's have it there where the record gives the Chinese or Japanese one only: "山水 冊頁-Landscape MET DP161194".
 */
private fun title(file: String, name: String): String {
    val english = ENGLISH.find(name.replace(HIDDEN, ""))?.groupValues?.get(2)?.let(::plainHtml).orEmpty()
    val fileName = file.removePrefix("File:").replace(EXTENSION, "").replace('_', ' ')
    val written = plainHtml(name).ifEmpty { fileName }
    val title = when {
        english.isNotEmpty() -> english
        GOOGLE_NAME.containsMatchIn(fileName) -> fileName.replace(GOOGLE_NAME, "").substringAfter(" - ")
        written.any { it.isLetter() } && written.none(::isLatin) -> fileName.dropWhile { !isLatin(it) }
        else -> written
    }
    return title.tidied()
}

/** The last code of the Latin letters with their accents. */
private const val LATIN_END = 0x24F

private fun isLatin(char: Char): Boolean = char.isLetter() && char.code <= LATIN_END

private val EXTENSION = Regex("""\.(?:jpe?g|png|tiff?)$""", RegexOption.IGNORE_CASE)

/** What files are called that is no part of a title: where they come from, which copy they are, a number. */
private val FILE_NOTES = Regex(
    """^\d{14}!|\s*\(Unsplash[^)]*\)|\s+unsplash$|\s+(?:with(?:out)? labels|courtesy copy|LOC \d+)\b""" +
        """|\s+0\d$|\s*\(\d{5,}\)$|\s+(?-i:MET) (?:[A-Z]+-?)?\d[\w .-]*$""",
    RegexOption.IGNORE_CASE,
)
private val LANGUAGE = Regex("""^(?:English|French|German|Dutch|Italian|Spanish|Polish|Danish|Swedish|Norwegian): """)
private val WRAPPED = Regex("""^(?:\((.*)\)|\[(.*)]|"(.*)"|“(.*)”)$""")
private val NO_WORDS =
    Regex("""(?:DSC|IMG|DJI|MG)[\s\d_-]*\S*|(?=\S*\d)(?=\S*[-_])\S+|[\d\W_]*""", RegexOption.IGNORE_CASE)
private const val LONGEST_TITLE = 140

private fun String.tidied(): String {
    var text = this
    // A note can hide another one behind it: "View without labels LOC 123".
    repeat(2) { text = text.replace(EXTENSION, "").replace(FILE_NOTES, "").trim(' ', '.', ',', '-') }
    text = text.replace(LANGUAGE, "")
    text = WRAPPED.matchEntire(text)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() } ?: text
    return if (NO_WORDS.matches(text)) "Untitled" else text.shortened(LONGEST_TITLE)
}

/** This title without the name of its [artist] before or after it. */
private fun String.without(artist: String): String {
    val parts = split(" - ")
    val rest = parts.filterNot { folded(it.trim()) == folded(artist) }
    return if (rest.isEmpty() || rest.size == parts.size) this else rest.joinToString(" - ")
}

/** Everything after a name that is not the name: years, where they were born, what they did, who engraved it. */
private val AFTER_NAME = Regex(
    """\s*(?:\([^)]*\d[^)]*\)|\s[–—]\s|;| # |\bBorn in\b|\bDetails on\b|, (?:active|c\.|circa)? ?\d).*$""",
    RegexOption.IGNORE_CASE,
)
private val NOBODY = Regex(
    """(?:unknown|anonym|unidentified|unbekannt|inconnu|desconocid|sconosciut|onbekend|not known|n/a|\?).*""",
    RegexOption.IGNORE_CASE,
)
private const val LONGEST_NAME = 80

private fun artist(html: String): String {
    // Unsplash writes a photographer as "Johannes Groll" and then a link with the account's name.
    val name = plainHtml(if ("unsplash.com/" in html) html.substringBefore("<a ").ifBlank { html } else html)
        .removePrefix("Creator:").replace(AFTER_NAME, "").trim(' ', ',', '-').withoutFullStop()
    val inOrder = name.lastNameLast()
    return if (inOrder.isEmpty() || NOBODY.matches(inOrder)) NOBODY_KNOWN else inOrder.shortened(LONGEST_NAME)
}

private val DAY = Regex("""^(\d{4})-\d\d(?:-\d\d)?(?:[ T].*)?$""")
private val NO_DATE = Regex("""(?:unknown|undated|n\.?d\.?|no date).*""", RegexOption.IGNORE_CASE)
private val AND_THE_SCANS = Regex(""";\s*(?:199\d|20\d\d)-\d\d-\d\d.*$""")
private val YEARS_APART = Regex("""(\d) [-–] (\d)""")

/** The first year of which a day in a painting's or a map's record is the day somebody scanned it. */
private const val SCANNED_SINCE = 1990
private const val LONGEST_DATE = 40

private fun dateOfWork(text: String): String {
    val year = DAY.matchEntire(text)?.groupValues?.get(1)
    val date = when {
        year != null -> year.takeIf { it.toInt() < SCANNED_SINCE }.orEmpty()
        NO_DATE.matches(text) -> ""
        else -> text.replace(AND_THE_SCANS, "").replace(YEARS_APART, "$1-$2").removeSurrounding("(", ")")
    }
    return date.takeIf { it.length <= LONGEST_DATE }.orEmpty()
}

/** This text cut at a space so that it fits into [length] letters. */
private fun String.shortened(length: Int): String =
    if (this.length <= length) this else take(length).substringBeforeLast(' ').trimEnd(' ', ',', ';', ':') + "…"
