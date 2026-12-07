package com.axora.app.data.network

import com.axora.app.domain.model.ImageFormat
import com.axora.app.domain.model.ImageModel
import com.axora.app.util.ImageSpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File

/**
 * Сборка multipart-тела для Workers AI.
 *
 * Схемы входа у моделей разные: FLUX.2 принимает prompt/width/height/seed/guidance и
 * input_image_0..3, а у FLUX.1 Schnell разрешены только prompt и steps, поэтому лишние
 * поля дают отказ запроса. Что именно можно отправлять, решает [ImageModel.capabilities].
 */
object ImageRequestFactory {

    private const val PROMPT_LIMIT = 2048

    fun generationBody(prompt: String, format: ImageFormat, modelId: String?, seed: Int): RequestBody {
        val capabilities = ImageModel.capabilities(modelId)
        val (width, height) = ImageSpec.generationSize(format)
        return MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("prompt", prompt.take(PROMPT_LIMIT))
            .apply {
                if (capabilities.acceptsSize) {
                    addFormDataPart("width", width.toString())
                    addFormDataPart("height", height.toString())
                }
                if (capabilities.acceptsSeed) {
                    addFormDataPart("seed", seed.toString())
                }
            }
            .build()
    }

    fun editBody(
        prompt: String,
        input: File,
        inputFileName: String,
        outputWidth: Int,
        outputHeight: Int,
        seed: Int
    ): RequestBody = MultipartBody.Builder()
        .setType(MultipartBody.FORM)
        .addFormDataPart("prompt", prompt.take(PROMPT_LIMIT))
        .addFormDataPart("input_image_0", inputFileName, input.asRequestBody(JPEG))
        .addFormDataPart("width", outputWidth.toString())
        .addFormDataPart("height", outputHeight.toString())
        .addFormDataPart("seed", seed.toString())
        .build()

    private val JPEG = "image/jpeg".toMediaType()
}
