package com.kuo.wearbrowser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImprovementsTest {

    @Test
    fun suggestionsRankHostPrefixFirstAndDedupe() {
        val bookmarks = listOf(SavedPage("Example Docs", "https://example.com/docs", 10))
        val history = listOf(
            SavedPage("Example", "https://example.com", 100),
            SavedPage("Example Docs", "https://example.com/docs", 200),
            SavedPage("Other", "https://other.example.org", 300),
        )
        val result = SuggestionEngine.suggest("exam", bookmarks, history, emptyList())
        assertEquals(3, result.size)
        // Bookmark wins the dedupe for the shared URL.
        assertEquals(1, result.count { it.url == "https://example.com/docs" })
        assertTrue(result.all { it.url.contains("example") })
    }

    @Test
    fun suggestionsEmptyQueryShowsBookmarksAndRecent() {
        // 2.2: empty query surfaces recent/bookmarked pages for one-tap open.
        val result = SuggestionEngine.suggest(
            "  ",
            listOf(SavedPage("A", "https://a.com")),
            emptyList(),
            emptyList(),
        )
        assertEquals(listOf("https://a.com"), result.map { it.url })
        // 空查詢也納入快速網站。
        val withQuick = SuggestionEngine.suggest(
            "",
            emptyList(),
            emptyList(),
            listOf(QuickSite("Example", "https://example.com")),
        )
        assertEquals(listOf("https://example.com"), withQuick.map { it.url })
    }

    @Test
    fun downloadNameSanitizesPathTraversal() {
        assertEquals(
            "evil.pdf",
            DownloadTools.guessFileName(
                "https://example.com/download",
                "attachment; filename=\"../../evil.pdf\"",
                "application/pdf",
            ),
        )
        assertNull(DownloadTools.sanitize("../.."))
        assertEquals("a_b_c.txt", DownloadTools.sanitize("a<b>c.txt"))
        // 以 UTF-8 byte 上限截斷並保留副檔名（預留 .part/重名後綴空間）。
        val longName = DownloadTools.sanitize("a".repeat(300) + ".pdf")
        assertEquals(DownloadTools.MAX_FILE_NAME_BYTES, longName?.length)
        assertTrue(longName!!.endsWith(".pdf"))
        assertEquals(
            DownloadTools.MAX_FILE_NAME_BYTES,
            DownloadTools.sanitize("b".repeat(300))?.length,
        )
    }

    @Test
    fun downloadNameByteCapHandlesCjkAndEmoji() {
        // 中文一字 3 bytes：截斷後總 byte 數不超上限、副檔名保留。
        val cjk = DownloadTools.sanitize("檔".repeat(200) + ".pdf")!!
        assertTrue(cjk.toByteArray(Charsets.UTF_8).size <= DownloadTools.MAX_FILE_NAME_BYTES)
        assertTrue(cjk.endsWith(".pdf"))
        // Emoji 是 surrogate pair（4 bytes），截斷不切半個字元。
        val emoji = DownloadTools.sanitize("😀".repeat(200) + ".png")!!
        assertTrue(emoji.toByteArray(Charsets.UTF_8).size <= DownloadTools.MAX_FILE_NAME_BYTES)
        assertTrue(emoji.endsWith(".png"))
        // 若切斷 surrogate pair，UTF-8 往返會出現替代字元而與原字串不同。
        assertEquals(emoji, String(emoji.toByteArray(Charsets.UTF_8), Charsets.UTF_8))
        // 加上 .part 與重名後綴仍在 255 bytes 內。
        val unique = DownloadTools.uniqueName(cjk) { it == cjk }
        assertTrue(unique.toByteArray(Charsets.UTF_8).size <= DownloadTools.MAX_FILE_NAME_BYTES)
        assertTrue((unique + ".part").toByteArray(Charsets.UTF_8).size <= 255)
    }

    @Test
    fun downloadNameDecodesRfc5987() {
        assertEquals(
            "名稱.pdf",
            DownloadTools.guessFileName(
                "https://example.com/download",
                "attachment; filename*=UTF-8''%E5%90%8D%E7%A8%B1.pdf",
                "application/pdf",
            ),
        )
    }

    @Test
    fun downloadUniqueNameAddsCounter() {
        val existing = setOf("file.pdf", "file (1).pdf")
        assertEquals(
            "file (2).pdf",
            DownloadTools.uniqueName("file.pdf") { it in existing },
        )
        assertEquals("new.pdf", DownloadTools.uniqueName("new.pdf") { false })
    }

    @Test
    fun privateTabDefaultsAndQuickSiteCap() {
        assertFalse(BrowserTab(id = 1, url = "https://example.com").isPrivate)
        assertTrue(BrowserTab(id = 2, url = "https://example.com", isPrivate = true).isPrivate)
        assertEquals(12, MAX_QUICK_SITES)
        assertTrue(DEFAULT_QUICK_SITES.size <= MAX_QUICK_SITES)
    }

    @Test
    fun translateLanguageNormalization() {
        assertEquals("zh-Hant", normalizeTranslateLanguage("zh-TW"))
        assertEquals("zh-Hans", normalizeTranslateLanguage("zh-CN"))
        assertEquals("ja", normalizeTranslateLanguage("ja"))
        assertEquals("zh-Hant", BrowserSettings().translateTargetLanguage)
        assertEquals("繁體中文", translateLanguageLabel("zh-Hant"))
    }

    @Test
    fun trackingAndHttpsDefaults() {
        val settings = BrowserSettings()
        assertTrue(settings.trackingProtection)
        assertFalse(settings.httpsOnly)
    }
}
