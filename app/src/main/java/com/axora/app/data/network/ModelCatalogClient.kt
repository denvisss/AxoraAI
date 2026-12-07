package com.axora.app.data.network

import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

// Живой каталог моделей: списки с серверов Groq и Cloudflare.
// Если запрос не удался — вызывающий код падает обратно на статический список.
class ModelCatalogClient(
    private val client: OkHttpClient,
    private val gson: Gson
) {

    /** ID моделей, доступных на аккаунте Cloudflare (_workers_ai). */
    suspend fun cloudflareImageModels(accountId: String, token: String): List<String> =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url("https://api.cloudflare.com/client/v4/accounts/$accountId/ai/models/search?task=Text-to-Image")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val raw = response.body?.string() ?: error("Empty body")
                parseCloudflareImageModels(raw)
            }
        }

    /** ID моделей Groq (chat completions). */
    suspend fun groqTextModels(apiKey: String): List<String> =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url("https://api.groq.com/openai/v1/models")
                .header("Authorization", "Bearer $apiKey")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val raw = response.body?.string() ?: error("Empty body")
                val parsed = gson.fromJson(raw, GroqModelsResponse::class.java)
                    ?: error("Bad JSON")
                parsed.data.orEmpty().mapNotNull { it.id }
            }
        }

    /**
     * Разбор ответа `/ai/models/search`.
     *
     * Поля ответа менялись между версиями API: где-то есть `availability`, где-то только
     * `name`/`id`. Раньше жёсткий фильтр по `availability` мог обнулить список и выключить
     * живой каталог целиком, поэтому фильтруем только если поле реально пришло.
     */
    fun parseCloudflareImageModels(raw: String): List<String> {
        val parsed = runCatching {
            gson.fromJson(raw, CloudflareModelsResponse::class.java)
        }.getOrNull() ?: return emptyList()
        return parsed.result.orEmpty()
            .asSequence()
            .filter { info ->
                val availability = info.availability
                availability == null || availability.any { it.equals("public", ignoreCase = true) }
            }
            .mapNotNull { it.name ?: it.id }
            .map { it.trim() }
            .filter { it.startsWith("@cf/") }
            .distinct()
            .toList()
    }
}

data class CloudflareModelsResponse(val result: List<CloudflareModelInfo>?)

data class CloudflareModelInfo(
    val name: String? = null,
    val id: String? = null,
    val availability: List<String>? = null,
    val task: CloudflareModelTask? = null
)

data class CloudflareModelTask(val name: String? = null)

data class GroqModelsResponse(val data: List<GroqModelInfo>?)

data class GroqModelInfo(val id: String? = null)
