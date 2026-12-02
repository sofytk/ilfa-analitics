package com.ilfa.llm

import com.sonchasapps.ilfa_analitics.llm.api.LocalTextGenerationClient
import com.sonchasapps.ilfa_analitics.llm.api.TextGenerationRequest
import com.sonchasapps.ilfa_analitics.llm.api.TextGenerationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

data class LocalLlmConfig(
    val endpoint: String = "http://127.0.0.1:8080/completion",
    val model: String = "",
    val timeoutSeconds: Long = 15,
)

class LlamaHttpTextGenerationClient(
    private val config: LocalLlmConfig = LocalLlmConfig(),
) : LocalTextGenerationClient {
    private val client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(2))
        .build()

    override suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        try {
            val uri = URI(config.endpoint)
            val probe = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(2))
                .GET()
                .build()
            val response = client.send(probe, HttpResponse.BodyHandlers.ofString())
            response.statusCode() in 200..499
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun generate(request: TextGenerationRequest): TextGenerationResult =
        withContext(Dispatchers.IO) {
            try {
                val redactedPrompt = PiiRedactor.redact(request.prompt)
                val body = """{"prompt":${quote(redactedPrompt)},"n_predict":${request.maxTokens},"temperature":0.2}"""
                val httpRequest = HttpRequest.newBuilder(URI(config.endpoint))
                    .timeout(Duration.ofSeconds(config.timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build()
                val response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString())
                if (response.statusCode() !in 200..299) return@withContext fallback()
                val text = parseCompletion(response.body())
                if (text.isBlank()) fallback() else TextGenerationResult(text, isFallback = false)
            } catch (_: Exception) {
                fallback()
            }
        }

    private fun fallback(): TextGenerationResult = TextGenerationResult(
        text = "Добрый день! Хотим предложить вам записаться на удобное время для профосмотра.",
        isFallback = true,
    )

    private fun parseCompletion(body: String): String {
        val contentIndex = body.indexOf("\"content\"")
        if (contentIndex >= 0) {
            val colon = body.indexOf(':', contentIndex)
            val firstQuote = body.indexOf('"', colon + 1)
            val start = firstQuote + 1
            var escaped = false
            val out = StringBuilder()
            var i = start
            while (i < body.length) {
                val c = body[i]
                if (escaped) {
                    out.append(if (c == 'n') '\n' else c)
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == '"') {
                    break
                } else {
                    out.append(c)
                }
                i++
            }
            return out.toString()
        }
        return ""
    }

    private fun quote(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
}

object PiiRedactor {
    private val phone = Regex("""(?<!\d)(?:\+7|8)[\s()-]*\d(?:[\s()-]*\d){9}(?!\d)""")
    private val date = Regex("""\b\d{2}[./-]\d{2}[./-]\d{4}\b""")
    private val fullName = Regex("""(?<![\p{L}])\p{Lu}[\p{L}'’-]*(?:\s+\p{Lu}[\p{L}'’-]*){1,2}(?![\p{L}])""")

    fun redact(value: String): String =
        value.replace(phone, "[телефон]")
            .replace(date, "[дата]")
            .replace(fullName, "[имя]")
}

