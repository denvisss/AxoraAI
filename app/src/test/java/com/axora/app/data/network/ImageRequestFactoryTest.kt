package com.axora.app.data.network

import com.axora.app.domain.model.ImageFormat
import com.axora.app.domain.model.ImageModel
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ImageRequestFactoryTest {

    private fun RequestBody.partNames(): List<String> {
        val multipart = this as MultipartBody
        return multipart.parts.mapNotNull { part ->
            part.headers?.get("Content-Disposition")
                ?.substringAfter("name=\"")?.substringBefore("\"")
        }
    }

    private fun RequestBody.asText(): String = Buffer().also { writeTo(it) }.readUtf8()

    @Test
    fun flux2BodyCarriesSizeAndSeed() {
        val body = ImageRequestFactory.generationBody(
            prompt = "a red cat",
            format = ImageFormat.WIDE,
            modelId = ImageModel.DEFAULT.id,
            seed = 42
        )

        assertEquals(listOf("prompt", "width", "height", "seed"), body.partNames())
        val text = body.asText()
        assertTrue(text.contains("a red cat"))
        assertTrue(text.contains("1536"))
        assertTrue(text.contains("864"))
        assertTrue(text.contains("42"))
    }

    @Test
    fun schnellBodyOmitsUnsupportedFields() {
        // У FLUX.1 Schnell схема входа: только prompt и steps (additionalProperties=false).
        // Лишние width/height/seed приводят к отказу запроса.
        val body = ImageRequestFactory.generationBody(
            prompt = "a red cat",
            format = ImageFormat.SQUARE,
            modelId = "@cf/black-forest-labs/flux-1-schnell",
            seed = 42
        )

        assertEquals(listOf("prompt"), body.partNames())
    }

    @Test
    fun unknownModelGetsSizeAndSeed() {
        // Живой каталог Cloudflare отдаёт модели вне статического списка.
        val body = ImageRequestFactory.generationBody(
            prompt = "p",
            format = ImageFormat.SQUARE,
            modelId = "@cf/black-forest-labs/flux-2-klein-9b",
            seed = 7
        )

        assertEquals(listOf("prompt", "width", "height", "seed"), body.partNames())
    }

    @Test
    fun promptIsTruncatedToModelLimit() {
        val long = "x".repeat(5000)
        val body = ImageRequestFactory.generationBody(
            prompt = long,
            format = ImageFormat.SQUARE,
            modelId = ImageModel.DEFAULT.id,
            seed = 1
        )

        val prompt = (body as MultipartBody).parts.first().body.asText()
        assertEquals(2048, prompt.length)
    }

    @Test
    fun editBodyCarriesInputImageAndOutputSize() {
        val input = File.createTempFile("edit", ".jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        try {
            val body = ImageRequestFactory.editBody(
                prompt = "make the sky sunset",
                input = input,
                inputFileName = "source.jpg",
                outputWidth = 800,
                outputHeight = 608,
                seed = 11
            )

            assertEquals(
                listOf("prompt", "input_image_0", "width", "height", "seed"),
                body.partNames()
            )
            val imagePart = (body as MultipartBody).parts[1]
            assertTrue(imagePart.headers?.get("Content-Disposition")!!.contains("filename=\"source.jpg\""))
            assertEquals("image/jpeg", imagePart.body.contentType().toString())
            assertFalse(body.asText().contains("input_image_1"))
        } finally {
            input.delete()
        }
    }
}
