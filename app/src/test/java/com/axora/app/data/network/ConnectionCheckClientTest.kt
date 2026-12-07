package com.axora.app.data.network

import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionCheckClientTest {

    private fun clientReturning(code: Int, body: String): ConnectionCheckClient {
        val okhttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("test")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        return ConnectionCheckClient(okhttp, Gson())
    }

    @Test
    fun groqSuccessReturnsLatencyAndModelCount() = runBlocking {
        val client = clientReturning(200, """{"data":[{"id":"a"},{"id":"b"}]}""")
        val result = client.checkGroq("gsk_test")
        assertTrue(result is ConnectionCheckClient.Result.Ok)
        assertEquals(2, (result as ConnectionCheckClient.Result.Ok).models)
    }

    @Test
    fun cloudflareSuccessCountsModels() = runBlocking {
        val client = clientReturning(200, """{"result":[{"name":"@cf/x"}],"success":true}""")
        val result = client.checkCloudflare("acc", "token")
        assertTrue(result is ConnectionCheckClient.Result.Ok)
        assertEquals(1, (result as ConnectionCheckClient.Result.Ok).models)
    }

    @Test
    fun blankKeysDoNotHitTheNetwork() = runBlocking {
        // Клиент, который упадёт, если к нему обратятся.
        val exploding = OkHttpClient.Builder()
            .addInterceptor { throw AssertionError("network must not be called") }
            .build()
        val client = ConnectionCheckClient(exploding, Gson())
        assertEquals(ConnectionCheckClient.Result.NoKeys, client.checkGroq("  "))
        assertEquals(ConnectionCheckClient.Result.NoKeys, client.checkCloudflare("", "token"))
        assertEquals(ConnectionCheckClient.Result.NoKeys, client.checkCloudflare("acc", ""))
    }

    @Test
    fun unauthorizedMeansInvalidKey() = runBlocking {
        val client = clientReturning(401, """{"error":"unauthorized"}""")
        assertEquals(ConnectionCheckClient.Result.InvalidKey, client.checkGroq("gsk_bad"))
    }

    @Test
    fun forbiddenAndNotFoundAreDistinguished() = runBlocking {
        assertEquals(
            ConnectionCheckClient.Result.Forbidden,
            clientReturning(403, "{}").checkCloudflare("acc", "token")
        )
        assertEquals(
            ConnectionCheckClient.Result.NotFound,
            clientReturning(404, "{}").checkCloudflare("bad-account", "token")
        )
    }

    @Test
    fun cloudflareErrorMessageIsExtracted() = runBlocking {
        val body = """{"success":false,"errors":[{"code":7003,"message":"Could not route"}]}"""
        val result = clientReturning(200, body).checkCloudflare("acc", "token")
        assertTrue(result is ConnectionCheckClient.Result.Failure)
        assertEquals("Could not route", (result as ConnectionCheckClient.Result.Failure).detail)
    }

    @Test
    fun serverErrorBecomesFailureWithCode() = runBlocking {
        val result = clientReturning(500, "boom").checkGroq("gsk_test")
        assertTrue(result is ConnectionCheckClient.Result.Failure)
        assertTrue((result as ConnectionCheckClient.Result.Failure).detail.contains("500"))
    }

    @Test
    fun requestGoesToProviderWithBearerToken() = runBlocking {
        var captured: Request? = null
        val okhttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                captured = chain.request()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("ok")
                    .body("""{"data":[]}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        ConnectionCheckClient(okhttp, Gson()).checkGroq("gsk_secret")
        assertEquals("api.groq.com", captured?.url?.host)
        assertEquals("Bearer gsk_secret", captured?.header("Authorization"))
    }
}
