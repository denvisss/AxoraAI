package com.axora.app.util

/**
 * Приведение ответа модели «улучши промпт» к чистому тексту.
 *
 * Модели почти всегда добавляют служебную обёртку: «Вот улучшенный промпт:»,
 * тройные кавычки, кавычки-ёлочки или переносы строк. Всё это попало бы в поле ввода
 * и потом в саму генерацию, поэтому срезаем заранее — и проверяем это тестом.
 */
object PromptCleaner {

    private val PREFIXES = listOf(
        "improved prompt:", "enhanced prompt:", "final prompt:", "prompt:",
        "улучшенный промпт:", "готовый промпт:", "промпт:"
    )

    fun clean(raw: String, limit: Int = 1000): String {
        var text = raw.trim()
        // ```prompt ... ``` — снимаем внешний fence, внутренние оставляем как есть.
        if (text.startsWith("```")) {
            text = text.removePrefix("```").substringAfter('\n', "").removeSuffix("```").trim()
        }
        PREFIXES.firstOrNull { text.lowercase().startsWith(it) }
            ?.let { text = text.substring(it.length).trim() }
        text = text
            .removeSurrounding("\"")
            .removeSurrounding("'")
            .removeSurrounding("«", "»")
            .trim()
        return text.replace(Regex("\\s+"), " ").take(limit).trim()
    }
}
