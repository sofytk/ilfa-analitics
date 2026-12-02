package com.sonchasapps.ilfa_analitics.llm.api

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString

@Serializable
data class TextGenerationRequest(
    val prompt: String,
    val systemPrompt: String? = null,
    val maxTokens: Int = 256,
)

@Serializable
data class TextGenerationResult(
    val text: String,
    val isFallback: Boolean,
)

interface LocalTextGenerationClient {
    suspend fun isAvailable(): Boolean
    suspend fun generate(request: TextGenerationRequest): TextGenerationResult
}

@Serializable
data class CampaignCopyJson(
    val subject: String,
    val message: String,
    val tone: String,
    val reason: String,
    val assumptions: List<String>,
    val reviewWarnings: List<String>,
)

object CampaignCopyJsonParser {
    private val json = Json {
        ignoreUnknownKeys = false
        isLenient = false
    }

    fun parse(text: String): CampaignCopyJson? = try {
        json.decodeFromString<CampaignCopyJson>(text.trim().removePrefix("```json").removeSuffix("```").trim())
    } catch (_: Exception) {
        null
    }
}

