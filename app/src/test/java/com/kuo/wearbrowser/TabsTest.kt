package com.kuo.wearbrowser

import org.junit.Assert.assertEquals
import org.junit.Test

class TabsTest {
    @Test
    fun tabLimitIsFive() {
        assertEquals(5, MAX_TABS)
    }

    @Test
    fun tabKeepsUrlAndTitle() {
        val tab = BrowserTab(id = 7L, title = "Example", url = "https://example.com")
        assertEquals("https://example.com", tab.url)
        assertEquals("Example", tab.title)
    }
}
