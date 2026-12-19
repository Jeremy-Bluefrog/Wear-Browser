package com.kuo.wearbrowser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlToolsTest {
    @Test
    fun domainGetsHttps() {
        assertEquals(
            "https://example.com/path",
            UrlTools.normalize("example.com/path", SearchEngine.Google),
        )
    }

    @Test
    fun localhostGetsHttp() {
        assertEquals(
            "http://localhost:8080",
            UrlTools.normalize("localhost:8080", SearchEngine.Google),
        )
    }

    @Test
    fun wordsBecomeSearch() {
        assertEquals(
            "https://duckduckgo.com/?q=wear%20os%20browser",
            UrlTools.normalize("wear os browser", SearchEngine.DuckDuckGo),
        )
    }

    @Test
    fun existingHttpsUrlIsKept() {
        assertEquals(
            "https://www.google.com/search?q=wear",
            UrlTools.normalize("https://www.google.com/search?q=wear", SearchEngine.Bing),
        )
    }

    @Test
    fun webUrlDetection() {
        assertTrue(UrlTools.isWebUrl("https://example.com"))
        assertTrue(UrlTools.isWebUrl("http://example.com"))
        assertFalse(UrlTools.isWebUrl("mailto:test@example.com"))
        assertFalse(UrlTools.isWebUrl(null))
        // host 為空不合格。
        assertFalse(UrlTools.isWebUrl("https://"))
        assertFalse(UrlTools.isWebUrl("https:///path"))
        assertFalse(UrlTools.isWebUrl("https://:8080"))
        assertFalse(UrlTools.isWebUrl("https://?q=1"))
        // 整串含空白/控制字元不合格。
        assertFalse(UrlTools.isWebUrl("https://exam ple.com"))
        assertFalse(UrlTools.isWebUrl("https://example.com/a b"))
        assertFalse(UrlTools.isWebUrl(" https://example.com"))
        assertFalse(UrlTools.isWebUrl("https://example.com/\u0001"))
        assertTrue(UrlTools.isWebUrl("https://example.com:8080/path?q=1"))
        assertTrue(UrlTools.isWebUrl("http://[::1]:8080/"))
    }

    @Test
    fun hostLabelRemovesWww() {
        assertEquals("example.com", UrlTools.hostLabel("https://www.example.com/path"))
    }
}
