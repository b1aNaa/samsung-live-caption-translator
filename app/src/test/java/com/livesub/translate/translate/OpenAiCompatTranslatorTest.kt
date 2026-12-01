package com.livesub.translate.translate

import org.junit.Assert.assertEquals
import org.junit.Test

class OpenAiCompatTranslatorTest {

    @Test
    fun reasoningBlocksAreNotShownAsSubtitles() {
        assertEquals(
            "我们走吧。",
            OpenAiCompatTranslator.stripReasoning("<think>\nThe user wants a translation…\n</think>\n\n我们走吧。"),
        )
    }

    @Test
    fun anUnfinishedReasoningBlockIsDroppedEntirely() {
        assertEquals("", OpenAiCompatTranslator.stripReasoning("<think>still thinking about"))
    }

    @Test
    fun plainAnswersAreUntouched() {
        assertEquals("你好，世界", OpenAiCompatTranslator.stripReasoning("  你好，世界\n"))
    }
}
