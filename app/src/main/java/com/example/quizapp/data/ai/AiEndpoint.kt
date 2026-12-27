package com.example.quizapp.data.ai

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Request
import java.io.IOException

/** Свой сервер вместо адреса провайдера: заменяется начало URL, путь запроса остаётся. */
object AiEndpoint {
    /** Подставляется вместо пустого ключа для своих серверов и на сервер не отправляется. */
    const val NO_KEY = "no-key"

    private val defaultPrefixes = listOf(
        "https://generativelanguage.googleapis.com/v1beta",
        "https://api.openai.com/v1",
        "https://api.anthropic.com/v1",
        "https://api.deepseek.com",
        "https://openrouter.ai/api/v1"
    )

    fun rewrite(request: Request, baseUrl: String): Request {
        val url = request.url.toString()
        val prefix = defaultPrefixes.firstOrNull { url.startsWith(it) } ?: return request
        // Падать с ошибкой, а не молча отправлять запрос и ключ на адрес по умолчанию
        val target = (baseUrl.trim().trimEnd('/') + url.removePrefix(prefix)).toHttpUrlOrNull()
            ?: throw IOException("Неверный адрес сервера: $baseUrl")
        val withoutKey = request.header("Authorization") == "Bearer $NO_KEY" ||
            request.header("x-api-key") == NO_KEY ||
            request.header("x-goog-api-key") == NO_KEY ||
            request.url.queryParameter("key") == NO_KEY
        val builder = request.newBuilder()
        if (withoutKey) {
            builder.removeHeader("Authorization")
                .removeHeader("x-api-key")
                .removeHeader("x-goog-api-key")
                .url(target.newBuilder().removeAllQueryParameters("key").build())
        } else {
            builder.url(target)
        }
        return builder.build()
    }

    fun interceptor(baseUrl: String) = Interceptor { chain -> chain.proceed(rewrite(chain.request(), baseUrl)) }
}
