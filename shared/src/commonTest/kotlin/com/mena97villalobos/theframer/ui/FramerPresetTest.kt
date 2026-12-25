package com.mena97villalobos.theframer.ui

import com.mena97villalobos.designsystem.theme.ThemePresets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class FramerPresetTest {
    @Test
    fun inTheDarkASheetAndADialogStandOutFromThePage() {
        val dark = FramerPreset.darkColors
        assertNotEquals(dark.ScreenBg, dark.SheetBg)
        // The scheme's own raised colour, as menus have it, and none of ours.
        assertEquals(ThemePresets.Classic.darkColors.Elevated, dark.SheetBg)
        assertEquals(ThemePresets.Classic.darkColors.Elevated, dark.DialogBg)
    }

    @Test
    fun everythingElseIsClassic() {
        val classic = ThemePresets.Classic
        assertEquals(classic.lightColors, FramerPreset.lightColors)
        assertEquals(classic.metrics, FramerPreset.metrics)
        val dark = FramerPreset.darkColors
        val before = classic.darkColors
        assertEquals(before, dark.copy(SheetBg = before.SheetBg, DialogBg = before.DialogBg))
    }
}
