package com.axora.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextModelTest {

    @Test
    fun catalogMatchesLiveProviderIds() {
        assertEquals(
            listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b", "qwen/qwen3.8-27b"),
            TextModel.catalog.map { it.id }
        )
    }

    @Test
    fun everyModelHasCloudflareFallback() {
        TextModel.catalog.forEach { model ->
            assertTrue("no cloudflare id for ${model.id}", model.cloudflareId.startsWith("@cf/"))
        }
    }

    @Test
    fun qwenUsesInstructModeAndSupportsVision() {
        val qwen = TextModel.byId("qwen/qwen3.8-27b")!!
        // Groq: thinking mode даёт пустой content при max_tokens=2048.
        assertEquals("none", qwen.reasoningEffort)
        assertTrue(qwen.supportsVision)
    }

    @Test
    fun gptOssModelsUseLowReasoning() {
        assertEquals("low", TextModel.byId("openai/gpt-oss-120b")!!.reasoningEffort)
        assertEquals("low", TextModel.byId("openai/gpt-oss-20b")!!.reasoningEffort)
    }

    @Test
    fun defaultIsFirstModel() {
        assertEquals("openai/gpt-oss-120b", TextModel.DEFAULT.id)
        assertEquals(TextModel.catalog.first(), TextModel.DEFAULT)
    }

    @Test
    fun unknownIdFallsBackToDefaultCloudflareModel() {
        assertEquals(TextModel.DEFAULT_CLOUDFLARE_ID, TextModel.cloudflareIdFor("gone/model"))
        assertEquals(TextModel.DEFAULT_CLOUDFLARE_ID, TextModel.cloudflareIdFor(null))
        assertEquals("@cf/openai/gpt-oss-20b", TextModel.cloudflareIdFor("openai/gpt-oss-20b"))
    }

    @Test
    fun visionModelIdIsWorkersAiModel() {
        assertTrue(TextModel.CLOUDFLARE_VISION_ID.startsWith("@cf/"))
        assertNotNull(TextModel.byId("openai/gpt-oss-120b"))
        assertNull(TextModel.byId("nope"))
    }
}
