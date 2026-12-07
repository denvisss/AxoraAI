package com.axora.app.domain.model

// Текстовые модели. Порядок в catalog — порядок в селекторе: сверху самая мощная.
//
// Список сверен с живыми каталогами: Groq — openai/gpt-oss-120b, openai/gpt-oss-20b,
// qwen/qwen3.8-27b (preview); Workers AI — @cf/openai/gpt-oss-*-*, @cf/qwen/qwen3.8-27b.
// cloudflareId нужен для фолбэка, когда Groq недоступен: у провайдеров разные id.
data class TextModel(
    val id: String,
    val displayName: String,
    val description: String,
    /** Аналог на Workers AI (используется при фолбэке с Groq). */
    val cloudflareId: String,
    /** reasoning_effort для Groq: null — параметр не отправляем. */
    val reasoningEffort: String? = null,
    /** Модель понимает картинки (vision). */
    val supportsVision: Boolean = false
) {
    companion object {
        private val GPT_120B = TextModel(
            id = "openai/gpt-oss-120b",
            displayName = "GPT-OSS 120B",
            description = "Самая умная",
            cloudflareId = "@cf/openai/gpt-oss-120b",
            // gpt-oss — reasoning-модель: без low-режима лимит токенов уходит на «размышления».
            reasoningEffort = "low"
        )
        private val GPT_20B = TextModel(
            id = "openai/gpt-oss-20b",
            displayName = "GPT-OSS 20B",
            description = "Заметно быстрее",
            cloudflareId = "@cf/openai/gpt-oss-20b",
            reasoningEffort = "low"
        )
        private val QWEN_27B = TextModel(
            id = "qwen/qwen3.8-27b",
            displayName = "Qwen 3.8 27B",
            description = "Универсальная, понимает картинки",
            cloudflareId = "@cf/qwen/qwen3.8-27b",
            // Инструкт-режим: без него ответ приходит пустым, а токены уходят на reasoning.
            reasoningEffort = "none",
            supportsVision = true
        )

        val catalog = listOf(GPT_120B, GPT_20B, QWEN_27B)

        val DEFAULT = GPT_120B
        val DEFAULT_CLOUDFLARE_ID = "@cf/meta/llama-3.3-70b-instruct-fp8-fast"

        // Vision на Workers AI: основная модель для картинок.
        const val CLOUDFLARE_VISION_ID = "@cf/meta/llama-4-scout-17b-16e-instruct"

        fun byId(id: String): TextModel? = catalog.firstOrNull { it.id == id }

        fun cloudflareIdFor(id: String?): String = byId(id.orEmpty())?.cloudflareId ?: DEFAULT_CLOUDFLARE_ID
    }
}
