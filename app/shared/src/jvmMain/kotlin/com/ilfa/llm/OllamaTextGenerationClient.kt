package com.ilfa.llm

import com.sonchasapps.ilfa_analitics.llm.api.LocalTextGenerationClient
import com.sonchasapps.ilfa_analitics.llm.api.TextGenerationRequest
import com.sonchasapps.ilfa_analitics.llm.api.TextGenerationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

class OllamaTextGenerationClient(
    private val baseUrl: String = "http://127.0.0.1:11434",
    private val model: String = OllamaModelSetup.MODEL_ID,
) : LocalTextGenerationClient {
    private val client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(2))
        .build()

    override suspend fun isAvailable(): Boolean {
        val status = OllamaModelSetup(baseUrl, model).status()
        return status.ollamaAvailable && status.modelInstalled
    }

    override suspend fun generate(request: TextGenerationRequest): TextGenerationResult =
        withContext(Dispatchers.IO) {
            try {
                val system = PiiRedactor.redact(
                    request.systemPrompt
                        ?: "Составь короткий нейтральный маркетинговый черновик на русском. Не давай медицинских советов и не обещай результат. Верни только текст для проверки сотрудником.",
                )
                val prompt = PiiRedactor.redact(request.prompt)
                val body = buildJsonObject {
                    put("model", model)
                    put("stream", false)
                    put("messages", buildJsonArray {
                        add(buildJsonObject {
                            put("role", "system")
                            put("content", system)
                        })
                        add(buildJsonObject {
                            put("role", "user")
                            put("content", prompt)
                        })
                    })
                    put("options", buildJsonObject { put("num_predict", request.maxTokens) })
                }.toString()
                val httpRequest = HttpRequest.newBuilder(URI("$baseUrl/api/chat"))
                    .timeout(Duration.ofSeconds(90))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build()
                val response = client.send(httpRequest, HttpResponse.BodyHandlers.ofString())
                if (response.statusCode() !in 200..299) return@withContext fallback()
                val text = Json.parseToJsonElement(response.body()).jsonObject["message"]
                    ?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
                if (text.isBlank()) fallback() else TextGenerationResult(text, isFallback = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                fallback()
            }
        }

    private fun fallback() = TextGenerationResult(
        text = "Локальная модель недоступна. Черновик не создан.",
        isFallback = true,
    )
}
