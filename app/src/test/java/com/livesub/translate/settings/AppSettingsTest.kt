package com.livesub.translate.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

    @Test
    fun customEngineAllowsBlankKeyForLocalServers() {
        val local = AppSettings(
            engine = Engine.CUSTOM,
            customBaseUrl = "http://192.168.1.5:11434/v1",
            customModel = "qwen2.5:7b",
            customKey = "",
        )
        assertTrue(local.hasCredentials)
        assertFalse(local.copy(customModel = "").hasCredentials)
        assertFalse(local.copy(customBaseUrl = "").hasCredentials)
    }

    @Test
    fun customPromptChangesTranslatorConfigWhereSupported() {
        val qwen = AppSettings(engine = Engine.QWEN, qwenKey = "k")
        assertNotEquals(qwen.translatorConfig(), qwen.copy(customPrompt = "casual tone").translatorConfig())
        val deepseek = AppSettings(engine = Engine.DEEPSEEK, deepseekKey = "k")
        assertNotEquals(deepseek.translatorConfig(), deepseek.copy(customPrompt = "casual tone").translatorConfig())
        val baidu = AppSettings(engine = Engine.BAIDU, baiduAppId = "id", baiduKey = "k")
        assertEquals(baidu.translatorConfig(), baidu.copy(customPrompt = "ignored").translatorConfig())
    }

    @Test
    fun newEnumsResolveAndFallBackSafely() {
        assertEquals(SubtitleColor.AMBER, SubtitleColor.of("amber"))
        assertEquals(SubtitleColor.WHITE, SubtitleColor.of("unknown"))
        assertEquals(SubtitleAlign.START, SubtitleAlign.of("start"))
        assertEquals(SubtitleAlign.CENTER, SubtitleAlign.of(null))
        assertEquals(TargetLang.ES, TargetLang.of("es"))
        assertEquals(TargetLang.FR, TargetLang.of("fr"))
        assertEquals(TargetLang.DE, TargetLang.of("de"))
    }
}
