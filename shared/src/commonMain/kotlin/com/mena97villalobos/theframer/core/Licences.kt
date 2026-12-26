package com.mena97villalobos.theframer.core

/** The licences the parts of this app come under, each with the [file] its text ships in. */
internal enum class Licence(val label: String, val file: String) {
    Apache("Apache License 2.0", "apache-2.0.txt"),
    OpenFont("SIL Open Font License 1.1", "ofl-1.1.txt"),
    Slf4j("MIT License", "slf4j-mit.txt"),
}

/** Something this app is made of and somebody else wrote: its [name], [owner] and [licence]. */
internal data class AppPart(val name: String, val owner: String, val licence: Licence)

/** The libraries and fonts in the app. One that joins the APK joins this list. */
internal val appParts: List<AppPart> = listOf(
    AppPart("AndroidX and Jetpack Compose", "The Android Open Source Project", Licence.Apache),
    AppPart("Compose Multiplatform, Kotlin and Ktor", "JetBrains s.r.o. and contributors", Licence.Apache),
    AppPart("ComposeDesignSystem", "Bryan Mena Villalobos", Licence.Apache),
    AppPart("Coil", "Coil Contributors", Licence.Apache),
    AppPart("OkHttp and Okio", "Square, Inc.", Licence.Apache),
    AppPart("Accompanist and Guava", "Google LLC", Licence.Apache),
    AppPart("JSpecify", "The JSpecify Authors", Licence.Apache),
    AppPart("kaml", "Charles Korn", Licence.Apache),
    AppPart("SnakeYAML Engine KMP", "Krzysztof Krzemiński and contributors", Licence.Apache),
    AppPart("UrlEncoder", "Erik C. Thauvin and contributors", Licence.Apache),
    AppPart("SLF4J", "QOS.ch", Licence.Slf4j),
    AppPart("IBM Plex Sans and IBM Plex Mono", "Copyright 2017, 2018 IBM Corp.", Licence.OpenFont),
    AppPart("Inter", "Copyright 2016 The Inter Project Authors", Licence.OpenFont),
    AppPart("JetBrains Mono", "Copyright 2020 The JetBrains Mono Project Authors", Licence.OpenFont),
    AppPart(
        "Source Serif 4",
        "Copyright 2014-2021 Adobe Systems Incorporated, with Reserved Font Name 'Source'",
        Licence.OpenFont,
    ),
)

/**
 * [text] with each paragraph on one line, for a screen narrower than the 70 or so characters a licence is broken at. A
 * line in capitals is a heading and stays by itself.
 */
internal fun unwrapped(text: String): String = text.trim().split(PARAGRAPH_BREAK).joinToString("\n\n") { paragraph ->
    paragraph.lines().map { it.trim() }.reduce { joined, line ->
        val heading = joined.substringAfterLast('\n').let { it == it.uppercase() }
        joined + (if (heading) "\n" else " ") + line
    }
}

private val PARAGRAPH_BREAK = Regex("""\n\s*\n""")

/** The whole text of [licence]. */
internal expect suspend fun readLicence(licence: Licence): String
