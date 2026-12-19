package com.kuo.wearbrowser

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadingUiTest {

    @Test
    fun pageLoadingPhaseDecisions() {
        assertEquals(
            LoadingPhase.Idle,
            pageLoadingPhase(false, 0, false, true, false),
        )
        assertEquals(
            LoadingPhase.Indeterminate,
            pageLoadingPhase(true, 0, false, true, false),
        )
        assertEquals(
            LoadingPhase.Determinate,
            pageLoadingPhase(true, 42, false, true, false),
        )
        assertEquals(
            LoadingPhase.Indeterminate,
            pageLoadingPhase(true, 100, false, true, false),
        )
        assertEquals(
            LoadingPhase.Indeterminate,
            pageLoadingPhase(false, 0, false, true, true),
        )
        assertEquals(
            LoadingPhase.Error,
            pageLoadingPhase(false, 0, true, true, false),
        )
        assertEquals(
            LoadingPhase.Offline,
            pageLoadingPhase(false, 0, false, false, false),
        )
        // Loading wins over offline (retry in flight), error wins over idle.
        assertEquals(
            LoadingPhase.Determinate,
            pageLoadingPhase(true, 10, false, false, false),
        )
    }

    @Test
    fun arcGeometryStaysInsideSpan() {
        assertEquals(0f, arcSweepDegrees(0f), 0.001f)
        assertEquals(LOADING_ARC_SPAN_DEGREES, arcSweepDegrees(1f), 0.001f)
        assertEquals(LOADING_ARC_SPAN_DEGREES, arcSweepDegrees(2f), 0.001f)
        val spanStart = -90f - LOADING_ARC_SPAN_DEGREES / 2f
        val spanEnd = -90f + LOADING_ARC_SPAN_DEGREES / 2f
        for (phase in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val start = indeterminateArcStartDegrees(phase)
            assertTrue(start >= spanStart)
            assertTrue(start + INDETERMINATE_SEGMENT_DEGREES <= spanEnd + 0.001f)
        }
    }

    @Test
    fun downloadFractionOnlyWithRealTotal() {
        assertNull(downloadProgressFraction(50, 0))
        assertNull(downloadProgressFraction(50, -1))
        assertEquals(0.5f, downloadProgressFraction(50, 100)!!, 0.001f)
        assertEquals(1f, downloadProgressFraction(150, 100)!!, 0.001f)
        assertEquals(0f, downloadProgressFraction(0, 100)!!, 0.001f)
    }

    @Test
    fun waveAndMorphStayBounded() {
        for (x in 0..200 step 7) {
            val y = wavyOffsetY(x.toFloat(), 0.3f, 54f, 6f)
            assertTrue(y in -6f..6f)
        }
        assertEquals(0f, wavyOffsetY(10f, 0f, 0f, 6f), 0.001f)
        for (t in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            assertTrue(morphCornerFraction(t) in 0.2f..0.55f)
        }
    }

    /**
     * Dynamic-colour regression guard: no hardcoded colours in UI code.
     * Allowlist: Theme.kt brand fallback scheme (used only when dynamic
     * colour is off/unavailable) and the Tile brand fallback ints in
     * BrowserTileService.kt (same condition). The launcher icon keeps
     * the user's own SVG colours and is XML, not scanned here.
     */
    @Test
    fun noHardcodedColorsOutsideBrandFallback() {
        val sourceRoot = findSourceRoot()
        assertTrue("source root not found from ${System.getProperty("user.dir")}", sourceRoot != null)
        val allowlist = setOf("Theme.kt", "BrowserTileService.kt")
        // Pure black/white are exempt: readableOnColor's WCAG contrast
        // fallback must be achromatic extremes, not a theme colour.
        val hardcoded = Regex(
            """Color\(0x|Color\.(White|Black|Gray|DarkGray|LightGray|Red|Green|Blue|Yellow|Cyan|Magenta)\b|0xFF(?!000000|FFFFFF)[0-9A-Fa-f]{6}\.toInt\(\)""",
        )
        val offenders = mutableListOf<String>()
        sourceRoot!!.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name !in allowlist }
            .forEach { file ->
                file.readLines().forEachIndexed { index, line ->
                    if (hardcoded.containsMatchIn(line)) {
                        offenders += "${file.name}:${index + 1}: ${line.trim()}"
                    }
                }
            }
        assertTrue("hardcoded colours found:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    private fun findSourceRoot(): File? {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            val candidates = listOf(
                File(dir, "app/src/main/java/com/kuo/wearbrowser"),
                File(dir, "src/main/java/com/kuo/wearbrowser"),
            )
            candidates.firstOrNull { it.isDirectory }?.let { return it }
            dir = dir.parentFile
        }
        return null
    }
}
