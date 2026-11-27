package com.spectraq.app.ui.fresh

import com.spectraq.app.theme.FreshColorHex
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Requirement FS-11: Colour tokens light and dark: text pairs >= 4.5:1,
 * ink on bg/card >= 7:1.
 */
class FS_11_TokensReadableInSunlightTest {

    @Test
    fun `FS-11 light theme text pairs meet WCAG contrast ratio requirements`() {
        // High-contrast ink (big numbers, main text) >= 7.0:1
        val inkOnBg = computeContrastRatio(FreshColorHex.INK_LIGHT, FreshColorHex.BG_LIGHT)
        assertTrue("ink on bg in light mode must be >= 7.0:1, got $inkOnBg", inkOnBg >= 7.0)

        val inkOnCard = computeContrastRatio(FreshColorHex.INK_LIGHT, FreshColorHex.CARD_LIGHT)
        assertTrue("ink on card in light mode must be >= 7.0:1, got $inkOnCard", inkOnCard >= 7.0)

        // General text pairs >= 4.5:1
        val ink2OnBg = computeContrastRatio(FreshColorHex.INK2_LIGHT, FreshColorHex.BG_LIGHT)
        assertTrue("ink2 on bg in light mode must be >= 4.5:1, got $ink2OnBg", ink2OnBg >= 4.5)

        val ink2OnCard = computeContrastRatio(FreshColorHex.INK2_LIGHT, FreshColorHex.CARD_LIGHT)
        assertTrue("ink2 on card in light mode must be >= 4.5:1, got $ink2OnCard", ink2OnCard >= 4.5)

        val brandInkOnBrand = computeContrastRatio(FreshColorHex.BRAND_INK_LIGHT, FreshColorHex.BRAND_LIGHT)
        assertTrue("brandInk on brand in light mode must be >= 4.5:1, got $brandInkOnBrand", brandInkOnBrand >= 4.5)

        val okOnOkBg = computeContrastRatio(FreshColorHex.OK_LIGHT, FreshColorHex.OK_BG_LIGHT)
        assertTrue("ok on okBg in light mode must be >= 4.5:1, got $okOnOkBg", okOnOkBg >= 4.5)

        val warnOnWarnBg = computeContrastRatio(FreshColorHex.WARN_LIGHT, FreshColorHex.WARN_BG_LIGHT)
        assertTrue("warn on warnBg in light mode must be >= 4.5:1, got $warnOnWarnBg", warnOnWarnBg >= 4.5)

        val badOnBadBg = computeContrastRatio(FreshColorHex.BAD_LIGHT, FreshColorHex.BAD_BG_LIGHT)
        assertTrue("bad on badBg in light mode must be >= 4.5:1, got $badOnBadBg", badOnBadBg >= 4.5)
    }

    @Test
    fun `FS-11 dark theme text pairs meet WCAG contrast ratio requirements`() {
        // High-contrast ink >= 7.0:1
        val inkOnBg = computeContrastRatio(FreshColorHex.INK_DARK, FreshColorHex.BG_DARK)
        assertTrue("ink on bg in dark mode must be >= 7.0:1, got $inkOnBg", inkOnBg >= 7.0)

        val inkOnCard = computeContrastRatio(FreshColorHex.INK_DARK, FreshColorHex.CARD_DARK)
        assertTrue("ink on card in dark mode must be >= 7.0:1, got $inkOnCard", inkOnCard >= 7.0)

        // General text pairs >= 4.5:1
        val ink2OnBg = computeContrastRatio(FreshColorHex.INK2_DARK, FreshColorHex.BG_DARK)
        assertTrue("ink2 on bg in dark mode must be >= 4.5:1, got $ink2OnBg", ink2OnBg >= 4.5)

        val ink2OnCard = computeContrastRatio(FreshColorHex.INK2_DARK, FreshColorHex.CARD_DARK)
        assertTrue("ink2 on card in dark mode must be >= 4.5:1, got $ink2OnCard", ink2OnCard >= 4.5)

        val brandInkOnBrand = computeContrastRatio(FreshColorHex.BRAND_INK_DARK, FreshColorHex.BRAND_DARK)
        assertTrue("brandInk on brand in dark mode must be >= 4.5:1, got $brandInkOnBrand", brandInkOnBrand >= 4.5)

        val okOnOkBg = computeContrastRatio(FreshColorHex.OK_DARK, FreshColorHex.OK_BG_DARK)
        assertTrue("ok on okBg in dark mode must be >= 4.5:1, got $okOnOkBg", okOnOkBg >= 4.5)

        val warnOnWarnBg = computeContrastRatio(FreshColorHex.WARN_DARK, FreshColorHex.WARN_BG_DARK)
        assertTrue("warn on warnBg in dark mode must be >= 4.5:1, got $warnOnWarnBg", warnOnWarnBg >= 4.5)

        val badOnBadBg = computeContrastRatio(FreshColorHex.BAD_DARK, FreshColorHex.BAD_BG_DARK)
        assertTrue("bad on badBg in dark mode must be >= 4.5:1, got $badOnBadBg", badOnBadBg >= 4.5)
    }
}
