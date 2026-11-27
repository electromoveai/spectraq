package com.spectraq.app.ui.fresh

import androidx.compose.ui.unit.dp
import com.spectraq.app.theme.FreshDimens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Requirement FS-12: Touch targets >= 48 dp; huge buttons >= 72 dp;
 * tab height >= 64 dp (constants).
 */
class FS_12_TouchTargetsBigEnoughTest {

    @Test
    fun `FS-12 minimum touch target is at least 48 dp`() {
        assertTrue(
            "Minimum touch target must be at least 48 dp, got ${FreshDimens.touchMin}",
            FreshDimens.touchMin >= 48.dp
        )
    }

    @Test
    fun `FS-12 huge button height is at least 72 dp`() {
        assertTrue(
            "Huge button height must be at least 72 dp, got ${FreshDimens.btnHuge}",
            FreshDimens.btnHuge >= 72.dp
        )
        assertEquals(76.dp, FreshDimens.btnHuge)
    }

    @Test
    fun `FS-12 bottom tab bar height is at least 64 dp`() {
        assertTrue(
            "Tab bar height must be at least 64 dp, got ${FreshDimens.tabHeight}",
            FreshDimens.tabHeight >= 64.dp
        )
        assertEquals(64.dp, FreshDimens.tabHeight)
    }

    @Test
    fun `FS-12 step checkbox touch target is at least 48 dp`() {
        assertTrue(
            "Checkbox touch target must be at least 48 dp, got ${FreshDimens.checkBox}",
            FreshDimens.checkBox >= 48.dp
        )
        assertEquals(48.dp, FreshDimens.checkBox)
    }

    @Test
    fun `FS-12 layout dimensions match the handoff specification`() {
        assertEquals(16.dp, FreshDimens.spaceGutter)
        assertEquals(16.dp, FreshDimens.spaceCard)
        assertEquals(12.dp, FreshDimens.spaceGap)
        assertEquals(16.dp, FreshDimens.radiusCard)
        assertEquals(12.dp, FreshDimens.radiusBtn)
        assertEquals(18.dp, FreshDimens.radiusBtnHuge)
        assertEquals(480.dp, FreshDimens.maxContentWidth)
        assertEquals(110.dp, FreshDimens.bottomContentPadding)
    }
}
