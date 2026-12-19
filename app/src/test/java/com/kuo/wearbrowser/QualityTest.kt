package com.kuo.wearbrowser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityTest {

    @Test
    fun rotaryCurvePreciseThenAcceleratesAndCaps() {
        assertEquals(0f, rotaryScrollDelta(0f), 0.001f)
        // Small rotation stays close to linear (precise reading).
        assertTrue(rotaryScrollDelta(10f) in 13f..16f)
        // Fast spin accelerates beyond linear.
        assertTrue(rotaryScrollDelta(100f) > 200f)
        // Single event capped, sign preserved.
        assertEquals(420f, rotaryScrollDelta(10_000f), 0.001f)
        assertEquals(-420f, rotaryScrollDelta(-10_000f), 0.001f)
        assertTrue(rotaryScrollDelta(-10f) < 0f)
    }

    @Test
    fun emptyQuerySuggestionsShowRecentFirst() {
        val bookmarks = listOf(SavedPage("Bookmark", "https://b.example", 500))
        val history = listOf(
            SavedPage("Old", "https://old.example", 100),
            SavedPage("New", "https://new.example", 900),
            SavedPage("Bookmark", "https://b.example", 950),
        )
        val result = SuggestionEngine.suggest("", bookmarks, history, emptyList())
        assertEquals("https://b.example", result.first().url)
        assertEquals(3, result.size)
        assertEquals(1, result.count { it.url == "https://b.example" })
    }

    @Test
    fun nextTabIdIsMonotonic() {
        assertEquals(1000L, nextTabId(emptyList(), 1000L))
        assertEquals(1001L, nextTabId(listOf(1000L), 1000L))
        assertEquals(5000L, nextTabId(listOf(1000L, 4999L), 2000L))
    }

    @Test
    fun recordPageDedupesRepeatVisits() {
        // Same URL/title within the window: skip (visited + page-stop).
        assertFalse(
            shouldRecordPage("https://a.example", "A", 1_000L, "https://a.example", "A", 2_000L),
        )
        // Title arrived later: record to update it.
        assertTrue(
            shouldRecordPage("https://a.example", "", 1_000L, "https://a.example", "A", 2_000L),
        )
        // Different URL always records.
        assertTrue(
            shouldRecordPage("https://a.example", "A", 1_000L, "https://b.example", "B", 2_000L),
        )
        // Same page revisited after the window records again.
        assertTrue(
            shouldRecordPage("https://a.example", "A", 1_000L, "https://a.example", "A", 40_000L),
        )
    }

    @Test
    fun translateLanguagesSelectedAndDownloadedFirst() {
        val languages = listOf(
            "en" to "English",
            "ja" to "日本語",
            "zh-Hant" to "繁體中文",
            "ko" to "한국어",
            "fr" to "Français",
        )
        val ordered = orderTranslateLanguages(languages, selected = "ja", downloaded = setOf("ko"))
        assertEquals("ja", ordered[0].first)
        assertEquals("ko", ordered[1].first)
        // Curated order for the rest: zh-Hant before en before fr.
        assertEquals(listOf("zh-Hant", "en", "fr"), ordered.drop(2).map { it.first })
    }
}
