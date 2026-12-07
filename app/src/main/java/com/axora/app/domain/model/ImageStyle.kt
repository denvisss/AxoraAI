package com.axora.app.domain.model

import androidx.annotation.StringRes
import com.axora.app.R

/**
 * Художественный стиль изображения. Выбранный суффикс дописывается к промпту
 * после перевода на английский — модели-генераторы лучше понимают английские
 * термины, а пользователь пишет по-русски.
 */
enum class ImageStyle(
    @StringRes val titleRes: Int,
    val promptSuffix: String
) {
    NONE(R.string.style_none, ""),
    PHOTO(R.string.style_photo, "photorealistic, natural lighting, sharp focus, 50mm lens"),
    ANIME(R.string.style_anime, "anime style, clean line art, cel shading, vibrant colors"),
    RENDER_3D(R.string.style_render, "3D render, soft studio lighting, subsurface scattering, octane"),
    WATERCOLOR(R.string.style_watercolor, "watercolor painting, soft washes, textured paper"),
    CYBERPUNK(R.string.style_cyberpunk, "cyberpunk, neon lights, rainy night, cinematic"),
    MINIMAL(R.string.style_minimal, "minimalist, flat design, limited palette, clean composition");

    /** Промпт с добавленным стилем; для NONE возвращается исходный текст. */
    fun applyTo(prompt: String): String =
        if (promptSuffix.isBlank() || prompt.isBlank()) prompt else "$prompt, $promptSuffix"

    companion object {
        val DEFAULT = NONE

        fun byName(name: String?): ImageStyle =
            entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}
