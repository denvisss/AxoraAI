package com.axora.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonaTest {

    @Test
    fun catalogHasAllPersonasWithUniqueIds() {
        assertEquals(7, Persona.catalog.size)
        assertEquals(Persona.catalog.size, Persona.catalog.map { it.id }.distinct().size)
    }

    @Test
    fun everyPersonaExceptCustomHasSystemPrompt() {
        Persona.catalog.filter { it.id != Persona.ID_CUSTOM }.forEach {
            assertTrue("empty prompt for ${it.id}", it.systemPrompt.isNotBlank())
        }
        assertEquals("", Persona.CUSTOM.systemPrompt)
    }

    @Test
    fun defaultIsAssistant() {
        assertEquals(Persona.ID_ASSISTANT, Persona.DEFAULT_ID)
        assertEquals(Persona.ASSISTANT, Persona.byId(Persona.DEFAULT_ID))
    }

    @Test
    fun promptForKnownPersonaIgnoresCustomText() {
        val prompt = Persona.systemPromptFor(Persona.ID_TRANSLATOR, "мой промпт")
        assertEquals(Persona.TRANSLATOR.systemPrompt, prompt)
        assertNotEquals("мой промпт", prompt)
    }

    @Test
    fun customPersonaUsesUserText() {
        assertEquals("ты пират", Persona.systemPromptFor(Persona.ID_CUSTOM, "  ты пират  "))
    }

    @Test
    fun blankCustomPromptFallsBackToAssistant() {
        assertEquals(Persona.ASSISTANT.systemPrompt, Persona.systemPromptFor(Persona.ID_CUSTOM, "   "))
        assertEquals(Persona.ASSISTANT.systemPrompt, Persona.systemPromptFor(Persona.ID_CUSTOM, ""))
    }

    @Test
    fun unknownOrNullIdFallsBackToAssistant() {
        assertEquals(Persona.ASSISTANT.systemPrompt, Persona.systemPromptFor("nope", ""))
        assertEquals(Persona.ASSISTANT.systemPrompt, Persona.systemPromptFor(null, ""))
        assertNull(Persona.byId("nope"))
    }

    @Test
    fun allPromptsAskToAnswerInUserLanguage() {
        // Иначе переводчик и учитель начинали бы отвечать по-английски на русский вопрос.
        listOf(Persona.ASSISTANT, Persona.EDITOR, Persona.CODER, Persona.TEACHER, Persona.CRITIC).forEach {
            assertTrue(it.id, it.systemPrompt.contains("language", ignoreCase = true))
        }
    }
}
