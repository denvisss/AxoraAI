package com.axora.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptCleanerTest {

    @Test
    fun stripsRussianPrefix() {
        assertEquals(
            "a cat astronaut in a spacesuit",
            PromptCleaner.clean("Улучшенный промпт: a cat astronaut in a spacesuit")
        )
    }

    @Test
    fun stripsEnglishPrefixAndQuotes() {
        assertEquals("a cat", PromptCleaner.clean("Prompt: \"a cat\""))
        assertEquals("a cat", PromptCleaner.clean("Final prompt: «a cat»"))
    }

    @Test
    fun stripsCodeFence() {
        val raw = "```\na detailed photo of a cat\n```"
        assertEquals("a detailed photo of a cat", PromptCleaner.clean(raw))
        assertEquals("a cat", PromptCleaner.clean("```prompt\na cat\n```"))
    }

    @Test
    fun collapsesNewlinesAndExtraSpaces() {
        assertEquals("a cat in space", PromptCleaner.clean("a cat\n\n   in   space"))
    }

    @Test
    fun respectsLimit() {
        val long = "x".repeat(2000)
        assertEquals(100, PromptCleaner.clean(long, limit = 100).length)
    }

    @Test
    fun keepsInnerQuotesAndBackticks() {
        // Кавычки внутри промпта нужны (например, надпись на картинке) — их не трогаем.
        val cleaned = PromptCleaner.clean("\"a sign that says 'HELLO'\"")
        assertTrue(cleaned.contains("'HELLO'"))
    }

    @Test
    fun emptyInputStaysEmpty() {
        assertEquals("", PromptCleaner.clean(""))
        assertEquals("", PromptCleaner.clean("   "))
    }
}
