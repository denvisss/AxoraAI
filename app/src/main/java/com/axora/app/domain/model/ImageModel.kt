package com.axora.app.domain.model

// Модели генерации картинок на Cloudflare Workers AI. Порядок в catalog — порядок в селекторе:
// сверху самая мощная, она же по умолчанию.
//
// Возможности моделей в API различаются, и это важно: у FLUX.1 Schnell схема входа
// содержит только prompt и steps (additionalProperties=false), поэтому width/height/seed
// ему отправлять нельзя — запрос отклоняется. У FLUX.2 (dev / klein) есть width/height
// (256–1920), seed, guidance и до четырёх input_image_0..3 для правки по референсу.
data class ImageModel(
    val id: String,
    val displayName: String,
    val description: String,
    /** Принимает width/height. */
    val acceptsSize: Boolean = true,
    /** Принимает seed. */
    val acceptsSeed: Boolean = true,
    /** Принимает input_image_0 (правка по референсу). */
    val supportsEditing: Boolean = false
) {
    /** Что можно отправить выбранной модели. */
    data class Capabilities(
        val acceptsSize: Boolean,
        val acceptsSeed: Boolean,
        val supportsEditing: Boolean
    )

    companion object {
        private val KLEIN_9B = ImageModel(
            id = "@cf/black-forest-labs/flux-2-klein-9b",
            displayName = "FLUX.2 Klein 9B",
            description = "Klein 9B — мощнее и чуть медленнее",
            supportsEditing = true
        )
        private val KLEIN_4B = ImageModel(
            id = "@cf/black-forest-labs/flux-2-klein-4b",
            displayName = "FLUX.2 Klein 4B",
            description = "Быстрая, по умолчанию",
            supportsEditing = true
        )
        private val FLUX_2_DEV = ImageModel(
            id = "@cf/black-forest-labs/flux-2-dev",
            displayName = "FLUX.2 Dev",
            description = "Максимальное качество, медленная",
            supportsEditing = true
        )
        private val FLUX_1_SCHNELL = ImageModel(
            id = "@cf/black-forest-labs/flux-1-schnell",
            displayName = "FLUX.1 Schnell",
            description = "Очень быстрая, 12B, фиксированный размер",
            acceptsSize = false,
            acceptsSeed = false
        )
        val DEFAULT = KLEIN_4B

        // Запасная модель для правки по референсу, когда выбрана модель без поддержки картинки на входе.
        val EDIT_DEFAULT = KLEIN_9B

        val catalog = listOf(
            KLEIN_9B,
            KLEIN_4B,
            FLUX_2_DEV,
            FLUX_1_SCHNELL
        )

        // Не показываем в селекторе устаревшие и слишком дорогие модели:
        // Leonardo тратит ~2–3 тыс. Neurons за кадр при бесплатных 10 тыс./день,
        // а старые SDXL/SD1.5 карточки Cloudflare то снимает, то возвращает.
        val excludedIds = setOf(
            "@cf/stabilityai/stable-diffusion-xl-base-1.0",
            "@cf/runwayml/stable-diffusion-v1-5-inpainting",
            "@cf/bytedance/stable-diffusion-xl-lightning",
            "@cf/lykon/dreamshaper-8-lcm",
            "@cf/leonardo/lucid-origin",
            "@cf/leonardo/phoenix-1.0"
        )

        fun byId(id: String): ImageModel? = catalog.firstOrNull { it.id == id }

        fun supportsEditing(id: String): Boolean = byId(id)?.supportsEditing == true

        /**
         * Возможности произвольного id: живой каталог Cloudflare отдаёт модели,
         * которых нет в статическом списке. Для незнакомой модели считаем, что
         * размер и seed она принимает (так ведут себя все FLUX на Workers AI),
         * а правку по референсу — нет: иначе запрос молча упадёт.
         */
        fun capabilities(id: String?): Capabilities = byId(id.orEmpty())?.let {
            Capabilities(it.acceptsSize, it.acceptsSeed, it.supportsEditing)
        } ?: Capabilities(acceptsSize = true, acceptsSeed = true, supportsEditing = false)
    }
}
