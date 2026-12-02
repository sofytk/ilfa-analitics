package com.ilfa.llm

import com.sonchasapps.ilfa_analitics.llm.api.LocalModelProgress
import com.sonchasapps.ilfa_analitics.llm.api.LocalModelSetup
import com.sonchasapps.ilfa_analitics.llm.api.LocalModelStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

class OllamaModelSetup(
    private val baseUrl: String = "http://127.0.0.1:11434",
    private val model: String = MODEL_ID,
) : LocalModelSetup {
    private val client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(2))
        .build()

    override suspend fun status(): LocalModelStatus = withContext(Dispatchers.IO) {
        try {
            val request = HttpRequest.newBuilder(URI("$baseUrl/api/tags"))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build()
            val response = client.send(request, HttpResponse.BodyHandlers.ofString())
            if (response.statusCode() !in 200..299) {
                return@withContext LocalModelStatus(ollamaAvailable = false, modelInstalled = false)
            }
            val models = Json.parseToJsonElement(response.body()).jsonObject["models"]?.jsonArray.orEmpty()
            LocalModelStatus(
                ollamaAvailable = true,
                modelInstalled = models.any { entry ->
                    val json = entry.jsonObject
                    (json["name"] ?: json["model"])?.jsonPrimitive?.contentOrNull == model
                },
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            LocalModelStatus(ollamaAvailable = false, modelInstalled = false)
        }
    }

    override fun download(): Flow<LocalModelProgress> = channelFlow {
        withContext(Dispatchers.IO) {
            val payload = JsonObject(
                mapOf("model" to JsonPrimitive(model), "stream" to JsonPrimitive(true)),
            ).toString()
            val request = HttpRequest.newBuilder(URI("$baseUrl/api/pull"))
                .timeout(Duration.ofMinutes(30))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build()
            val response = client.send(request, HttpResponse.BodyHandlers.ofLines())
            if (response.statusCode() !in 200..299) {
                response.body().close()
                throw IllegalStateException("Ollama pull failed with HTTP ${response.statusCode()}")
            }
            response.body().use { lines ->
                val iterator = lines.iterator()
                while (iterator.hasNext()) {
                    val event = Json.parseToJsonElement(iterator.next()).jsonObject
                    event["error"]?.jsonPrimitive?.contentOrNull?.let {
                        throw IllegalStateException("Ollama model download failed")
                    }
                    trySend(
                        LocalModelProgress(
                            status = localizedStatus(event["status"]?.jsonPrimitive?.contentOrNull),
                            completedBytes = event["completed"]?.jsonPrimitive?.longOrNull,
                            totalBytes = event["total"]?.jsonPrimitive?.longOrNull,
                        ),
                    ).getOrThrow()
                }
            }
        }
    }

    companion object {
        const val MODEL_ID = "hf.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF:Q4_K_M"
    }

    private fun localizedStatus(status: String?): String = when (status?.lowercase()) {
        "pulling manifest" -> "Подготовка модели"
        "verifying sha256 digest" -> "Проверка целостности"
        "writing manifest" -> "Сохранение модели"
        "success" -> "Модель загружена"
        "already exists" -> "Модель уже установлена"
        else -> if (status?.startsWith("pulling", ignoreCase = true) == true) {
            "Загрузка модели"
        } else {
            "Подготовка модели"
        }
    }
}
