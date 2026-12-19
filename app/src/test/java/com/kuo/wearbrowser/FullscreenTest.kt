package com.kuo.wearbrowser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FullscreenTest {

    @Test
    fun fullscreenActiveOnlyWhenChromeHidden() {
        // Setting on + controls recalled -> chrome visible, not fullscreen.
        assertFalse(isFullscreenActive(true, controlsVisible = true, videoFullscreen = false, findActive = false, menuOpen = false))
        // Setting on + controls hidden -> fullscreen.
        assertTrue(isFullscreenActive(true, controlsVisible = false, videoFullscreen = false, findActive = false, menuOpen = false))
        // Setting off -> never immersive, even if controls were hidden.
        assertFalse(isFullscreenActive(false, controlsVisible = false, videoFullscreen = false, findActive = false, menuOpen = false))
        // Video fullscreen hides chrome regardless of the setting.
        assertTrue(isFullscreenActive(false, controlsVisible = true, videoFullscreen = true, findActive = false, menuOpen = false))
        // Find bar / menu force chrome back.
        assertFalse(isFullscreenActive(true, controlsVisible = false, videoFullscreen = true, findActive = true, menuOpen = false))
        assertFalse(isFullscreenActive(true, controlsVisible = false, videoFullscreen = false, findActive = false, menuOpen = true))
    }

    @Test
    fun edgeRecallSwipeDirections() {
        val h = 800f
        val zone = 120f
        val threshold = 90f
        // Bottom edge swipe up recalls.
        assertTrue(isEdgeRecallSwipe(760f, 0f, -120f, h, zone, threshold))
        // Top edge swipe down recalls.
        assertTrue(isEdgeRecallSwipe(40f, 0f, 120f, h, zone, threshold))
        // Wrong directions do not.
        assertFalse(isEdgeRecallSwipe(760f, 0f, 120f, h, zone, threshold))
        assertFalse(isEdgeRecallSwipe(40f, 0f, -120f, h, zone, threshold))
        // Mid-screen drags (page scroll) do not.
        assertFalse(isEdgeRecallSwipe(400f, 0f, -200f, h, zone, threshold))
        // Horizontal-dominant (system swipe-back) never triggers.
        assertFalse(isEdgeRecallSwipe(760f, -200f, -120f, h, zone, threshold))
        // Below threshold does not.
        assertFalse(isEdgeRecallSwipe(760f, 0f, -50f, h, zone, threshold))
    }

    @Test
    fun fullscreenDefaultsOn() {
        assertTrue(BrowserSettings().fullscreenBrowsing)
    }
}
