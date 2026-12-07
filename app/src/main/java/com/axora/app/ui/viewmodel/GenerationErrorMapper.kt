package com.axora.app.ui.viewmodel

import com.axora.app.R
import com.axora.app.data.network.ApiErrors
import com.axora.app.data.repository.UserFacingException
import com.google.gson.JsonParser
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Перевод исключений провайдеров в понятный текст и решение о повторе.
 *
 * Вынесено из ViewModel: здесь нет ни состояния, ни корутин — только чистые функции,
 * поэтому правила легко покрыть тестами и менять, не трогая жизненный цикл генерации.
 */
class GenerationErrorMapper(private val strings: StringResolver) {

    fun message(e: Exception): String {
        // Текст уже собран (например, «Groq 403 + дневной лимит Cloudflare») — показываем как есть.
        if (e is UserFacingException) return e.message ?: strings.get(R.string.error_unknown)
        if (e is UnknownHostException || e is ConnectException) return strings.get(R.string.error_offline)
        if (e is SocketTimeoutException) return strings.get(R.string.error_timeout)
        // Прокси отвечает на CONNECT ошибкой — виноват прокси, а не сервис; подсказываем пользователю.
        if (e.message?.contains("response code for CONNECT", ignoreCase = true) == true) {
            return strings.get(R.string.error_proxy_connect)
        }
        if (e !is HttpException) {
            val detail = e.message
            if (detail.isNullOrBlank()) return strings.get(R.string.error_unknown)
            // Стриминг Groq/Cloudflare отдаёт код в тексте IOException.
            val code = HTTP_CODE_REGEX.find(detail)?.groupValues?.get(1)?.toIntOrNull()
            if (code == 429 && ApiErrors.isDailyNeuronLimit(detail)) {
                return strings.get(R.string.error_cf_daily_limit)
            }
            if (code == 401) return strings.get(R.string.error_invalid_key)
            if (code == 403) {
                // Cloudflare и Groq отвечают по-разному: CF — JSON с success/errors,
                // Groq при регион-блоке — plain «Forbidden» либо HTML-заглушка.
                return if (detail.contains("\"success\"") || detail.contains("\"errors\"")) {
                    strings.get(R.string.error_cf_forbidden)
                } else {
                    strings.get(R.string.error_groq_forbidden)
                }
            }
            return strings.get(R.string.error_unknown_detail, detail)
        }
        val body = runCatching { e.response()?.errorBody()?.string() }.getOrNull().orEmpty()
        // Cloudflare отклоняет промпт/изображение модерацией — объясняем понятным языком.
        if (body.contains("flagged", ignoreCase = true)) {
            return strings.get(R.string.error_flagged)
        }
        return when {
            e.code() == 401 -> strings.get(R.string.error_invalid_key)
            e.code() == 429 && ApiErrors.isDailyNeuronLimit(body) -> strings.get(R.string.error_cf_daily_limit)
            e.code() == 429 -> strings.get(R.string.error_rate_limited)
            e.code() == 403 -> strings.get(R.string.error_cf_forbidden)
            e.code() == 503 -> strings.get(R.string.error_service_unavailable)
            body.isBlank() -> strings.get(R.string.error_http, e.code())
            else -> strings.get(R.string.error_http_detail, e.code(), serverMessage(body) ?: body.take(200))
        }
    }

    /**
     * Стоит ли повторить запрос. Бесплатные тарифы троттлят (429) и отдают 502/503 —
     * такие ошибки проходят сами, а дневная квота, 401 и модерация — нет.
     */
    fun isTransient(e: Exception): Boolean {
        if (e is UserFacingException) return false
        if (e is HttpException) {
            // Дневная квота neurons (429 + 4006) сама не восстановится за секунды —
            // повтор только зря задерживает понятное сообщение.
            if (e.code() == 429) {
                // peek() читает тело, не расходуя буфер: message() покажет его же.
                // Именно readUtf8() без аргумента: readUtf8(64 * 1024) требует ровно
                // столько байт и на коротком теле бросает EOFException — тогда дневная
                // квота не распознавалась и запрос зря повторялся три раза.
                val body = runCatching {
                    e.response()?.errorBody()?.source()?.peek()?.use { it.readUtf8() }
                }.getOrNull().orEmpty()
                if (ApiErrors.isDailyNeuronLimit(body)) return false
            }
            return e.code() == 429 || e.code() == 502 || e.code() == 503
        }
        // Стриминг Groq/Cloudflare кидает IOException("HTTP 502: ...") вместо
        // HttpException — код вытаскиваем из текста, иначе повторов не будет.
        if (e is IOException) {
            val message = e.message.orEmpty()
            val code = HTTP_CODE_REGEX.find(message)?.groupValues?.get(1)?.toIntOrNull()
            if (code != null) {
                if (code == 429 && ApiErrors.isDailyNeuronLimit(message)) return false
                return code == 429 || code == 502 || code == 503
            }
        }
        // OCI-код Cloudflare 5028 = модель перегружена, приходит как HTTP-ошибка выше.
        return e is SocketTimeoutException || e is ConnectException
    }

    private fun serverMessage(body: String): String? = runCatching {
        val root = JsonParser.parseString(body).asJsonObject
        val error = root.get("error")
        if (error != null && error.isJsonObject) {
            val message = error.asJsonObject.get("message")
            val text = message?.takeIf { it.isJsonPrimitive }?.asString
            if (!text.isNullOrBlank()) return@runCatching text
        }
        root.get("message")?.takeIf { it.isJsonPrimitive }?.asString
            ?.takeIf { it.isNotBlank() }
            ?.let { return@runCatching it }
        // Cloudflare: {"errors":[[code,"text"]]} или {"errors":[{"message":"..."}]}
        val errors = root.get("errors")
        if (errors != null && errors.isJsonArray) {
            val first = errors.asJsonArray.firstOrNull() ?: return@runCatching null
            val text = when {
                first.isJsonArray -> first.asJsonArray.elementAtOrNull(1)?.takeIf { it.isJsonPrimitive }?.asString
                first.isJsonObject -> first.asJsonObject.get("message")?.takeIf { it.isJsonPrimitive }?.asString
                else -> null
            }
            if (!text.isNullOrBlank()) return@runCatching text
        }
        null
    }.getOrNull()

    companion object {
        private val HTTP_CODE_REGEX = Regex("HTTP\\s+(\\d{3})")
    }
}
