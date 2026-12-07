package com.axora.app.ui.viewmodel

import com.axora.app.R
import com.axora.app.data.repository.UserFacingException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class GenerationErrorMapperTest {

    private val strings = StringResolver { resId, args ->
        if (args.isEmpty()) "res:$resId" else "res:$resId:${args.joinToString("|")}"
    }
    private val mapper = GenerationErrorMapper(strings)

    private fun httpError(code: Int, body: String): HttpException =
        HttpException(Response.error<Any>(code, body.toResponseBody("text/plain".toMediaType())))

    @Test
    fun offlineAndTimeoutAreMapped() {
        assertEquals("res:${R.string.error_offline}", mapper.message(UnknownHostException("x")))
        assertEquals("res:${R.string.error_offline}", mapper.message(ConnectException("x")))
        assertEquals("res:${R.string.error_timeout}", mapper.message(SocketTimeoutException("x")))
    }

    @Test
    fun proxyConnectFailureIsExplained() {
        val error = IOException("Failed to connect: response code for CONNECT is 407")
        assertEquals("res:${R.string.error_proxy_connect}", mapper.message(error))
    }

    @Test
    fun userFacingMessageIsShownAsIs() {
        assertEquals("свой текст", mapper.message(UserFacingException("свой текст")))
    }

    @Test
    fun streamedHttpCodeIsParsedFromText() {
        assertEquals(
            "res:${R.string.error_cf_daily_limit}",
            mapper.message(IOException("""HTTP 429: {"errors":[[4006,"Daily limit"]]}"""))
        )
        assertEquals(
            "res:${R.string.error_invalid_key}",
            mapper.message(IOException("HTTP 401: unauthorized"))
        )
        assertEquals(
            "res:${R.string.error_groq_forbidden}",
            mapper.message(IOException("HTTP 403: Forbidden"))
        )
    }

    @Test
    fun httpCodesAreMapped() {
        assertEquals("res:${R.string.error_invalid_key}", mapper.message(httpError(401, "")))
        assertEquals("res:${R.string.error_rate_limited}", mapper.message(httpError(429, "too many")))
        assertEquals("res:${R.string.error_cf_forbidden}", mapper.message(httpError(403, "no")))
        assertEquals("res:${R.string.error_service_unavailable}", mapper.message(httpError(503, "")))
    }

    @Test
    fun moderationRejectionIsExplained() {
        assertEquals(
            "res:${R.string.error_flagged}",
            mapper.message(httpError(400, """{"errors":[{"message":"Prompt flagged by safety"}]}"""))
        )
    }

    @Test
    fun serverMessageIsExtractedFromJson() {
        val error = httpError(500, """{"error":{"code":"BAD","message":"Human readable"}}""")
        assertEquals("res:${R.string.error_http_detail}:500|Human readable", mapper.message(error))
    }

    @Test
    fun rateLimitAndServerErrorsAreTransient() {
        assertTrue(mapper.isTransient(httpError(429, "slow down")))
        assertTrue(mapper.isTransient(httpError(502, "")))
        assertTrue(mapper.isTransient(httpError(503, "")))
        assertTrue(mapper.isTransient(SocketTimeoutException("x")))
        assertTrue(mapper.isTransient(ConnectException("x")))
        assertTrue(mapper.isTransient(IOException("HTTP 503: overloaded")))
    }

    @Test
    fun dailyQuotaAndAuthAreNotRetried() {
        assertFalse(mapper.isTransient(httpError(429, """{"errors":[[4006,"Daily limit"]]}""")))
        assertFalse(mapper.isTransient(httpError(401, "")))
        assertFalse(mapper.isTransient(httpError(403, "")))
        assertFalse(mapper.isTransient(UserFacingException("x")))
        assertFalse(mapper.isTransient(IOException("no network")))
    }
}
