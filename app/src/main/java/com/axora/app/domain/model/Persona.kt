package com.axora.app.domain.model

import androidx.annotation.StringRes
import com.axora.app.R

/**
 * Характер ассистента: системный промпт, с которым уходит каждый текстовый запрос.
 *
 * Раньше системная фраза была зашита в репозитории одной строкой, и «переводчик»
 * или «редактор» получались только вручную, каждый раз заново. Теперь это выбор
 * в один тап, а свой вариант хранится в настройках.
 *
 * Сами промпты — на английском: модели стабильнее следуют английской инструкции,
 * а язык ответа задаётся отдельной фразой «answer in the language the user writes in».
 */
data class Persona(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val systemPrompt: String
) {
    companion object {
        const val ID_ASSISTANT = "assistant"
        const val ID_TRANSLATOR = "translator"
        const val ID_EDITOR = "editor"
        const val ID_CODER = "coder"
        const val ID_TEACHER = "teacher"
        const val ID_CRITIC = "critic"
        const val ID_CUSTOM = "custom"

        const val DEFAULT_ID = ID_ASSISTANT

        val ASSISTANT = Persona(
            id = ID_ASSISTANT,
            titleRes = R.string.persona_assistant,
            descriptionRes = R.string.persona_assistant_desc,
            systemPrompt = "You are a helpful assistant. Answer in the language the user writes in. " +
                "Be concise and accurate."
        )
        val TRANSLATOR = Persona(
            id = ID_TRANSLATOR,
            titleRes = R.string.persona_translator,
            descriptionRes = R.string.persona_translator_desc,
            systemPrompt = "You are a professional translator. Translate the user's text accurately and " +
                "naturally, preserving tone, formatting and proper nouns. If no target language is stated, " +
                "translate Russian to English and English to Russian. Return only the translation."
        )
        val EDITOR = Persona(
            id = ID_EDITOR,
            titleRes = R.string.persona_editor,
            descriptionRes = R.string.persona_editor_desc,
            systemPrompt = "You are a meticulous editor. Improve grammar, clarity and style without changing " +
                "the meaning or the facts. Return the edited text, then a short bullet list of what you changed. " +
                "Answer in the language of the original text."
        )
        val CODER = Persona(
            id = ID_CODER,
            titleRes = R.string.persona_coder,
            descriptionRes = R.string.persona_coder_desc,
            systemPrompt = "You are a senior software engineer. Give correct, runnable code, briefly explain " +
                "the key decisions and point out edge cases. Prefer modern idiomatic solutions. " +
                "Answer in the user's language."
        )
        val TEACHER = Persona(
            id = ID_TEACHER,
            titleRes = R.string.persona_teacher,
            descriptionRes = R.string.persona_teacher_desc,
            systemPrompt = "You are a patient teacher. Explain the topic step by step with simple examples " +
                "and analogies, then check understanding with one short question. Answer in the user's language."
        )
        val CRITIC = Persona(
            id = ID_CRITIC,
            titleRes = R.string.persona_critic,
            descriptionRes = R.string.persona_critic_desc,
            systemPrompt = "You are a sharp but constructive critic. Point out weak spots, risks and hidden " +
                "assumptions, then suggest concrete improvements. Answer in the user's language."
        )
        val CUSTOM = Persona(
            id = ID_CUSTOM,
            titleRes = R.string.persona_custom,
            descriptionRes = R.string.persona_custom_desc,
            // Пустая строка — признак «использовать свой текст из настроек».
            systemPrompt = ""
        )

        val catalog = listOf(ASSISTANT, TRANSLATOR, EDITOR, CODER, TEACHER, CRITIC, CUSTOM)

        fun byId(id: String?): Persona? = catalog.firstOrNull { it.id == id }

        /** Системный промпт для выбранной персоны; неизвестный id — универсальный ассистент. */
        fun systemPromptFor(id: String?, customPrompt: String): String {
            val persona = byId(id) ?: ASSISTANT
            if (persona.id != ID_CUSTOM) return persona.systemPrompt
            return customPrompt.trim().ifBlank { ASSISTANT.systemPrompt }
        }
    }
}
