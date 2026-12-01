package com.livesub.translate.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {

    @Test
    fun portraitAndLandscapeKeepTheirOwnOverlayFrame() {
        val s = AppSettings()
            .withOverlayWidth(landscape = false, fraction = 0.86f)
            .withOverlayPosition(landscape = false, fx = -0.01f, fy = 0.29f)
            .withOverlayWidth(landscape = true, fraction = 0.39f)
            .withOverlayPosition(landscape = true, fx = 0.12f, fy = 0.28f)

        assertEquals(0.86f, s.overlayWidth(landscape = false))
        assertEquals(0.39f, s.overlayWidth(landscape = true))
        assertEquals(-0.01f to 0.29f, s.overlayPosition(landscape = false))
        assertEquals(0.12f to 0.28f, s.overlayPosition(landscape = true))
    }

    @Test
    fun resetRestoresDefaultSizeAndPositionEverywhere() {
        val reset = AppSettings(displayCount = 7, fontSp = 20f)
            .withOverlayWidth(true, 0.5f)
            .withOverlayWidth(false, 0.9f)
            .withOverlayPosition(true, 0.1f, 0.2f)
            .withOverlayPosition(false, 0.3f, 0.4f)
            .withDefaultOverlayFrame()

        assertTrue(reset.overlayWidth(true).isNaN() && reset.overlayWidth(false).isNaN())
        assertTrue(reset.overlayPosition(true).first.isNaN() && reset.overlayPosition(false).second.isNaN())
        assertEquals(AppSettings().displayCount, reset.displayCount)
        assertEquals("other settings are untouched", 20f, reset.fontSp)
    }
}
