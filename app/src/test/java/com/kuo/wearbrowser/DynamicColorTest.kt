package com.kuo.wearbrowser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicColorTest {

    @Test
    fun dynamicColorNeedsBothSettingAndSystemScheme() {
        assertTrue(shouldUseDynamicColor(enabled = true, dynamicAvailable = true))
        assertFalse(shouldUseDynamicColor(enabled = true, dynamicAvailable = false))
        assertFalse(shouldUseDynamicColor(enabled = false, dynamicAvailable = true))
        assertFalse(shouldUseDynamicColor(enabled = false, dynamicAvailable = false))
        // Default is on, so existing installs follow the watch face.
        assertTrue(BrowserSettings().dynamicColor)
    }

    @Test
    fun contrastRatioBlackWhiteIsMaxAndSymmetric() {
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        assertEquals(21.0, contrastRatio(black, white), 0.01)
        assertEquals(contrastRatio(black, white), contrastRatio(white, black), 0.0001)
        assertEquals(1.0, contrastRatio(white, white), 0.0001)
    }

    @Test
    fun brandSchemePairsPassIconContrast() {
        // Top pill pairs from the brand fallback scheme (Theme.kt):
        // primary/onPrimary and secondaryContainer/onSecondaryContainer.
        assertTrue(contrastRatio(0xFFA8C7FA.toInt(), 0xFF062E6F.toInt()) >= 4.5)
        assertTrue(contrastRatio(0xFF0F5223.toInt(), 0xFFC4EED0.toInt()) >= 4.5)
        // Tile brand pairs.
        assertTrue(contrastRatio(0xFF0842A0.toInt(), 0xFFD3E3FD.toInt()) >= 4.5)
        assertTrue(contrastRatio(0xFF1B2436.toInt(), 0xFFF2F5FF.toInt()) >= 4.5)
    }

    @Test
    fun readableOnColorKeepsGoodPairAndFixesBadPair() {
        val darkBlue = 0xFF0842A0.toInt()
        val lightBlue = 0xFFD3E3FD.toInt()
        assertEquals(lightBlue, readableOnColor(darkBlue, lightBlue))
        // Near-identical foreground gets replaced with a readable one.
        val fixed = readableOnColor(darkBlue, 0xFF0A449E.toInt())
        assertTrue(contrastRatio(darkBlue, fixed) >= 3.0)
        // On a light background the fallback is black, on dark it is white.
        assertEquals(
            0xFF000000.toInt(),
            readableOnColor(0xFFF2F5FF.toInt(), 0xFFEDF0FA.toInt()),
        )
        assertEquals(
            0xFFFFFFFF.toInt(),
            readableOnColor(0xFF111827.toInt(), 0xFF1B2436.toInt()),
        )
    }
}
