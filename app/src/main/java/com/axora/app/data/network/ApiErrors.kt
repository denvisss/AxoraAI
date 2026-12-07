package com.axora.app.data.network

// Распознавание ошибок провайдеров, чтобы репозиторий и UI трактовали их одинаково.
object ApiErrors {

    // Cloudflare Workers AI, HTTP 429: 4006 — исчерпана дневная бесплатная квота
    // neurons; 3036/3040 — исторические коды того же класса.
    //
    // Проверяем именно коды и характерную формулировку, а не любое слово «neurons»:
    // иначе 429 от Groq с текстом про «tokens per minute» ошибочно показывался бы
    // как дневной лимит Cloudflare.
    private val DAILY_NEURON_CODES = listOf("4006", "3036", "3040")
    private val DAILY_NEURON_PHRASES = listOf(
        "daily free allocation",
        "used up your daily",
        "neurons per day",
        "daily neuron limit"
    )

    fun isDailyNeuronLimit(body: String): Boolean {
        if (body.isBlank()) return false
        val lower = body.lowercase()
        if (DAILY_NEURON_PHRASES.any { lower.contains(it) }) return true
        return DAILY_NEURON_CODES.any { code ->
            lower.contains("[$code") || lower.contains("\"$code\"")
        }
    }
}
