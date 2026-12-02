package com.sonchasapps.ilfa_analitics.llm.api

import kotlinx.coroutines.flow.Flow

data class LocalModelStatus(
    val ollamaAvailable: Boolean,
    val modelInstalled: Boolean,
)

data class LocalModelProgress(
    val status: String,
    val completedBytes: Long?,
    val totalBytes: Long?,
)

interface LocalModelSetup {
    suspend fun status(): LocalModelStatus
    fun download(): Flow<LocalModelProgress>
}
