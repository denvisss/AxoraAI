package com.axora.app.data.network

import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Единый разбор OpenAI-совместимого SSE-стрима: Groq и Workers AI отвечают одинаково
 * (`data: {"choices":[{"delta":{"content":"…"}}]}` + `data: [DONE]`).
 *
 * Раньше этот цикл был продублирован в NetworkModule и DefaultChatRepository — здесь
 * одна реализация: меньше кода, одинаковые ошибки и одинаковый троттлинг для обоих провайдеров.
 */
object ChatStream {

    // Обновлять UI на каждую дельту незачем: 30 кадров в секунду — предел восприятия,
    // а Markdown-парсинг на каждый токен заметно греет главный поток.
    private const val DELTA_THROTTLE_MS = 33L
    private const val ERROR_BODY_LIMIT = 300

    private val JSON = "application/json".toMediaType()
    private val gson = Gson()

    /**
     * Выполняет стрим-запрос и возвращает полный ответ.
     * [onDelta] вызывается с накопленным текстом (с троттлингом) и гарантированно
     * получает финальную версию перед возвратом.
     */
    suspend fun stream(
        client: OkHttpClient,
        url: String,
        authorization: String,
        requestJson: String,
        onDelta: (String) -> Unit
    ): String = suspendCancellableCoroutine { continuation ->
        val request = Request.Builder()
            .url(url)
            .header("Authorization", authorization)
            .header("Accept", "text/event-stream")
            .post(requestJson.toRequestBody(JSON))
            .build()
        val call = client.newCall(request)
        // Отмена корутины рвёт HTTP-вызов, иначе сокет живёт до таймаута.
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    try {
                        val body = resp.body ?: throw IOException("Empty response body")
                        if (!resp.isSuccessful) {
                            // Код всегда в начале сообщения: ChatViewModel по нему решает,
                            // повторять ли запрос (429/502/503).
                            throw IOException("HTTP ${resp.code}: ${errorDetail(body.string())}")
                        }
                        val full = StringBuilder()
                        val source = body.source()
                        var lastEmitAt = 0L
                        var lastEmittedLength = -1
                        while (true) {
                            val line = source.readUtf8Line() ?: break
                            if (!line.startsWith("data:")) continue
                            val payload = line.substring(5).trim()
                            if (payload == "[DONE]") break
                            val delta = parseDelta(payload)
                            if (delta.isEmpty()) continue
                            full.append(delta)
                            val now = System.currentTimeMillis()
                            if (now - lastEmitAt >= DELTA_THROTTLE_MS) {
                                lastEmitAt = now
                                lastEmittedLength = full.length
                                onDelta(full.toString())
                            }
                        }
                        // Финальная версия обязательно доходит до UI, даже если троттлинг
                        // съел последние дельты (быстрый ответ целиком).
                        if (full.isNotEmpty() && full.length != lastEmittedLength) onDelta(full.toString())
                        if (continuation.isActive) continuation.resume(full.toString())
                    } catch (t: Throwable) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(t as? IOException ?: IOException(t.message, t))
                        }
                    }
                }
            }
        })
    }

    private fun parseDelta(payload: String): String = runCatching {
        val root = gson.fromJson(payload, JsonObject::class.java)
        val choices = root.getAsJsonArray("choices") ?: return ""
        val first = choices.firstOrNull() as? JsonObject ?: return ""
        first.getAsJsonObject("delta")
            ?.get("content")
            ?.takeIf { it.isJsonPrimitive }
            ?.asString
            .orEmpty()
    }.getOrDefault("")

    // Тело ошибки сохраняем и при неудачном разборе — иначе причина 400/429 теряется.
    private fun errorDetail(raw: String): String = runCatching {
        val root = gson.fromJson(raw, JsonObject::class.java)
        root.getAsJsonObject("error")?.get("message")?.takeIf { it.isJsonPrimitive }?.asString
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: raw.take(ERROR_BODY_LIMIT)
}
