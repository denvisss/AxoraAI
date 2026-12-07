package com.axora.app.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Живая проверка ключей: один дешёвый GET к каждому провайдеру.
 *
 * Нужна, чтобы отличить «ключ не вставили» от «ключ неверный», «регион заблокирован»
 * и «нет сети» — без неё пользователь видит только «ошибка» после генерации.
 */
class ConnectionCheckClient(
    private val client: OkHttpClient,
    private val gson: com.google.gson.Gson
) {

    sealed interface Result {
        data class Ok(val latencyMs: Long, val models: Int) : Result
        data object NoKeys : Result
        data object InvalidKey : Result
        data object Forbidden : Result
        data object NotFound : Result
        data object Offline : Result
        data class Failure(val detail: String) : Result
    }

    suspend fun checkGroq(apiKey: String): Result = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext Result.NoKeys
        val request = Request.Builder()
            .url("https://api.groq.com/openai/v1/models")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .get()
            .build()
        execute(request) { body ->
            val parsed = runCatching { gson.fromJson(body, GroqModelsResponse::class.java) }.getOrNull()
            Result.Ok(0L, parsed?.data?.size ?: 0)
        }
    }

    suspend fun checkCloudflare(accountId: String, token: String): Result = withContext(Dispatchers.IO) {
        if (accountId.isBlank() || token.isBlank()) return@withContext Result.NoKeys
        val request = Request.Builder()
            .url("https://api.cloudflare.com/client/v4/accounts/${accountId.trim()}/ai/models/search?task=Text-to-Image")
            .header("Authorization", "Bearer ${token.trim()}")
            .get()
            .build()
        execute(request) { body ->
            val parsed = runCatching { gson.fromJson(body, CloudflareModelsResponse::class.java) }.getOrNull()
            if (parsed?.result == null && body.contains("\"success\":false")) {
                Result.Failure(extractCloudflareError(body))
            } else {
                Result.Ok(0L, parsed?.result?.size ?: 0)
            }
        }
    }

    private inline fun execute(request: Request, parse: (String) -> Result): Result {
        val started = System.currentTimeMillis()
        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                val result = when {
                    response.isSuccessful -> parse(body)
                    response.code == 401 -> Result.InvalidKey
                    response.code == 403 -> Result.Forbidden
                    response.code == 404 -> Result.NotFound
                    else -> Result.Failure("HTTP ${response.code}")
                }
                if (result is Result.Ok) result.copy(latencyMs = System.currentTimeMillis() - started) else result
            }
        } catch (_: UnknownHostException) {
            Result.Offline
        } catch (_: SocketTimeoutException) {
            Result.Offline
        } catch (e: IOException) {
            Result.Failure(e.message.orEmpty().take(120))
        }
    }

    // Cloudflare: {"errors":[{"code":7003,"message":"..."}]}
    private fun extractCloudflareError(body: String): String = runCatching {
        val root = gson.fromJson(body, com.google.gson.JsonObject::class.java)
        root.getAsJsonArray("errors")?.firstOrNull()?.asJsonObject
            ?.get("message")?.takeIf { it.isJsonPrimitive }?.asString
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Cloudflare error"
}
