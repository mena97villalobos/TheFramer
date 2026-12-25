package com.mena97villalobos.theframer.gallery

import kotlin.test.Test
import kotlin.test.assertEquals

private const val HIDDEN_DATE = """<div style="display: none;">date QS:P571,+1865-00-00T00:00:00Z/9</div>"""

private fun caption(
    file: String = "File:X.jpg",
    name: String = "",
    artist: String = "",
    date: String = "",
    kind: GalleryKind = GalleryKind.Paintings,
): CommonsCaption {
    val about = mapOf("ObjectName" to name, "Artist" to artist, "DateTimeOriginal" to date)
    return commonsCaption(file, { about[it].orEmpty() }, kind)
}

class CommonsCaptionTest {
    @Test
    fun hiddenNotesTagsAndEntitiesGo() {
        assertEquals("1865", plainHtml("1865$HIDDEN_DATE"))
        assertEquals("Rock & Roll “live” it's", plainHtml("Rock &amp; <i>Roll</i> &ldquo;live&rdquo; it&#039;s"))
        assertEquals("one two", plainHtml("<style data-x=\"1\">.a{color:red}</style>one<br/>two&nbsp;"))
        assertEquals("&lt; stays", plainHtml("&amp;lt; stays"))
        assertEquals("Žirovnica é", plainHtml("Žirovnica &#xe9;"))
        assertEquals("Sunset &unheard;", plainHtml("Sunset &#127749; &unheard;"))
    }

    @Test
    fun theEnglishTitleIsTakenOutOfSeveral() {
        val name = """<div class="fn"><div dir="ltr" lang="pl"><i>Myśliwi na śniegu</i></div>
            <div style="display:inline-block" dir="ltr" lang="en"><i>The Hunters in the Snow</i></div>
            <div style="display: none;">label QS:Len,"The Hunters in the Snow"</div></div>"""

        assertEquals("The Hunters in the Snow", caption(name = name).title)
    }

    @Test
    fun googlesFilesCarryTheTitleAfterThePainter() {
        val magpie = caption("File:Claude Monet - The Magpie - Google Art Project.jpg", "<i>La Pie</i>", "Claude Monet")

        assertEquals("The Magpie", magpie.title)
        assertEquals("Claude Monet", magpie.artist)
    }

    @Test
    fun aTitleInAnotherScriptGivesWayToTheOneInTheFilesName() {
        // The Met's own uploads, as Commons had them on 2026-12-25.
        val fuji = caption(
            file = "File:冨嶽三十六景 武陽佃島-Tsukudajima in Musashi Province (Buyō Tsukudajima) MET DP141089.jpg",
            name = """<div class="fn">冨嶽三十六景　武陽佃島</div>""",
        )
        assertEquals("Tsukudajima in Musashi Province (Buyō Tsukudajima)", fuji.title)

        assertEquals("Untitled", caption(file = "File:山水 冊頁.jpg", name = "山水 冊頁").title)
        assertEquals("Fälldin's Farm", caption(file = "File:山水-Farm.jpg", name = "Fälldin's Farm").title)
    }

    @Test
    fun whatOnlyNamesTheFileIsNoPartOfATitle() {
        fun title(name: String) = caption(name = name).title

        assertEquals("Lofoten, Norway", title("Lofoten, Norway (Unsplash)"))
        assertEquals("Postalm, Austria", title("Postalm, Austria (Unsplash OoQKL4cLZuc)"))
        assertEquals("Castle", title("Castle unsplash"))
        assertEquals("Two Children Teasing a Cat", title("Two Children Teasing a Cat MET 1994.142 2"))
        assertEquals("Gudvangen", title("Gudvangen MET DP-19487-001"))
        assertEquals("The day we met 3 cats", title("The day we met 3 cats"))
        assertEquals("Panorama of Yosemite", title("Panorama of Yosemite without labels"))
        assertEquals("Red lighthouse in Sokcho", title("Red lighthouse in Sokcho 02"))
        assertEquals("Zabreznica, Žirovnica 2014", title("Zabreznica, Žirovnica 2014"))
        assertEquals("Map of the island of Cuba", title("(Map of the island of Cuba). LOC 2003623399"))
        assertEquals("Winter op het IJ voor Amsterdam", title("Dutch: Winter op het IJ voor Amsterdam"))
    }

    @Test
    fun aNameWithoutWordsIsNoTitle() {
        listOf("DSC_0042", "IMG 1234", "Zivotnacestach-cz-lQ4ph919V1A-unsplash", "20140406").forEach {
            assertEquals("Untitled", caption(name = it).title, it)
        }
    }

    @Test
    fun thePaintersNameIsNotRepeatedInTheTitle() {
        val farm = caption(name = "Portrait of Charles Winter - Gustave Brion", artist = "Gustave Brion", date = "1850")

        assertEquals("Portrait of Charles Winter", farm.title)
        assertEquals("1850", farm.date)
    }

    @Test
    fun anUploadersNameAndDayGiveWayToThePainterInTheTitle() {
        val eaters = caption(
            name = "The Potato Eaters - Vincent Van Gogh",
            artist = "GoldenArtists",
            date = "2023-11-30 12:23:05",
        )

        assertEquals("The Potato Eaters", eaters.title)
        assertEquals("Vincent Van Gogh", eaters.artist)
        assertEquals("", eaters.date)
    }

    @Test
    fun whoPhotographedAPaintingDidNotPaintIt() {
        // From the live record on 2026-12-25; others by him say plain "2016-11-04".
        fun pieta(date: String, kind: GalleryKind = GalleryKind.Paintings) = caption(
            file = "File:Accademia - Pietà Martinengo by Giovanni Bellini Cat.883.jpg",
            artist = """<a href="//commons.wikimedia.org/wiki/User:Archaeodontosaurus">Didier Descouens</a>""",
            date = date,
            kind = kind,
        )

        listOf("Taken on 4&nbsp;November 2016", "2016-11-04").forEach { date ->
            assertEquals("Unknown artist", pieta(date).artist, date)
            assertEquals("", pieta(date).date, date)
            assertEquals("Accademia - Pietà Martinengo by Giovanni Bellini Cat.883", pieta(date).title, date)
        }
        assertEquals("Didier Descouens", pieta("Taken on 4 November 2016", GalleryKind.Photographs).artist)
    }

    @Test
    fun aPainterKeepsTheNameWhereOnlyTheScanIsOfOurTime() {
        val bellini = caption(artist = "Giovanni Bellini", date = "1490; 2016-09-13 09:44:17")
        assertEquals("Giovanni Bellini" to "1490", bellini.artist to bellini.date)

        val google = caption("File:Edouard Manet - Olympia - Google Art Project.jpg", "", "Édouard Manet", "2011-02-01")
        assertEquals("Édouard Manet", google.artist)

        val map = caption(artist = "Willem Blaeu", date = "2010-04-16 09:32:02", kind = GalleryKind.Maps)
        assertEquals("Willem Blaeu" to "", map.artist to map.date)
    }

    @Test
    fun aNameLosesItsLinksItsYearsAndItsTrade() {
        fun artist(html: String) = caption(artist = html).artist

        assertEquals("Frederic Church", artist("""<bdi><a href="x"><span>Frederic Church</span></a></bdi>"""))
        assertEquals("Ivan Aivazovsky", artist("Ivan Aivazovsky (1817 - 1900) – painter (Russian)<br> Born in X."))
        assertEquals("Shen Zhuo", artist("Creator:Shen Zhuo"))
        assertEquals("Vilhelms Purvītis", artist("Vilhelms Purvītis – Creator Details on Google Art Project"))
        assertEquals("Heinrich C. Berann", artist("Berann, Heinrich C.; United States. National Park Service"))
        assertEquals("Georges Seurat", artist("Seurat, Georges (1859 - 1891) – Artist (French)"))
        assertEquals("Jan Brueghel the Elder / Joos de Momper", artist("Jan Brueghel the Elder / Joos de Momper"))
    }

    @Test
    fun anUnsplashPhotographerIsNamedWithoutTheAccount() {
        val html = """Johannes Groll <a rel="nofollow" href="https://unsplash.com/@followhansi">followhansi</a>"""

        assertEquals("Johannes Groll", caption(artist = html, kind = GalleryKind.Photographs).artist)
    }

    @Test
    fun nobodyIsAnUnknownArtist() {
        listOf("", "Unknown authorUnknown author", "Anonymous", "unknown", "Desconocido").forEach {
            assertEquals("Unknown artist", caption(artist = it).artist, it)
        }
    }

    @Test
    fun aPhotographIsDatedByItsYear() {
        fun date(html: String) = caption(date = html, kind = GalleryKind.Photographs).date

        assertEquals("2016", date("2016-05-05"))
        assertEquals("2016", date("""23 August 2016 (according to <a href="x">Exif</a> data)"""))
        assertEquals("", date(""))
    }

    @Test
    fun aWorkIsNotDatedByTheDayItWasScanned() {
        fun date(html: String) = caption(date = html).date

        assertEquals("1865", date("1865$HIDDEN_DATE"))
        assertEquals("1868-1869", date("(1868 - 1869)"))
        assertEquals("circa 1650", date("circa 1650"))
        assertEquals("1585", date("1585-01-01"))
        assertEquals("", date("2010-04-16 09:32:02"))
        assertEquals("", date("Unknown date"))
    }
}
