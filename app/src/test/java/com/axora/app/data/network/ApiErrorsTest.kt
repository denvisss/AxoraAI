package com.axora.app.data.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiErrorsTest {

    @Test
    fun detectsCloudflareDailyQuotaByCode() {
        assertTrue(ApiErrors.isDailyNeuronLimit("""{"errors":[[4006,"Daily limit"]]}"""))
        assertTrue(ApiErrors.isDailyNeuronLimit("""{"errors":[{"code":"4006"}]}"""))
        assertTrue(ApiErrors.isDailyNeuronLimit("""{"errors":[[3036,"x"]]}"""))
    }

    @Test
    fun detectsCloudflareDailyQuotaByPhrase() {
        assertTrue(
            ApiErrors.isDailyNeuronLimit(
                "you have used up your daily free allocation of 10,000 neurons"
            )
        )
        assertTrue(ApiErrors.isDailyNeuronLimit("Daily neuron limit reached"))
    }

    @Test
    fun doesNotMistakeGroqRateLimitForCloudflareQuota() {
        // 429 от Groq про токены в минуту — это не дневная квота Cloudflare.
        assertFalse(
            ApiErrors.isDailyNeuronLimit(
                """{"error":{"message":"Rate limit reached for model on tokens per minute (TPM)"}}"""
            )
        )
        assertFalse(ApiErrors.isDailyNeuronLimit("429 Too Many Requests"))
        assertFalse(ApiErrors.isDailyNeuronLimit(""))
    }
}
