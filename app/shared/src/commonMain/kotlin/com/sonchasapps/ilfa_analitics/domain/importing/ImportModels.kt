package com.sonchasapps.ilfa_analitics.domain.importing

import kotlinx.coroutines.flow.Flow

enum class IssueSeverity { INFO, WARNING, ERROR }

data class ImportIssue(
    val severity: IssueSeverity,
    val sheetRow: String?,
    val field: String,
    val code: String,
    val redactedExample: String,
)

data class ImportProgress(
    val phase: String,
    val processed: Int,
    val total: Int,
    val filename: String? = null,
    val completed: Boolean = false,
    val importedFiles: Int = 0,
    val skippedFiles: Int = 0,
    val failedFiles: Int = 0,
)

data class ImportPreview(
    val discovered: Int,
    val skipped: Int,
    val ready: Int,
    val failed: Int,
    val visits: Int,
    val serviceLines: Int,
    val newPatients: Int,
    val existingPatients: Int,
    val warningCount: Int,
    val errorCount: Int,
    val issues: List<ImportIssue>,
)

sealed interface ImportPreviewStep {
    data class Progress(val progress: ImportProgress) : ImportPreviewStep
    data class Ready(val preview: ImportPreview) : ImportPreviewStep
}

interface ImportWorkflow {
    suspend fun chooseFiles(): List<String>
    fun preview(paths: List<String>): Flow<ImportPreviewStep>
    fun commit(paths: List<String>): Flow<ImportProgress>
}
