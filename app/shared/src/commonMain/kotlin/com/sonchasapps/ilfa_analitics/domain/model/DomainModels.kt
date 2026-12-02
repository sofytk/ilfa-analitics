package com.sonchasapps.ilfa_analitics.domain.model

data class Patient(
    val id: Long,
    val normalizedFullNameKey: String,
    val originalFullName: String,
    val normalizedFullName: String,
    val phone: String?,
    val gender: String?,
    val dateOfBirthIso: String?,
)

data class Visit(
    val id: Long,
    val patientId: Long,
    val visitTimestampEpochMs: Long,
    val doctor: String?,
    val sourceFileId: Long,
    val sheetRowReference: String,
)

data class ServiceLine(
    val id: Long,
    val visitId: Long,
    val serviceCatalogItemId: Long,
    val originalLabel: String,
    val normalizedLabel: String,
    val quantity: Int,
    val unitPriceMinor: Long?,
    val lineAmountMinor: Long?,
)

data class Doctor(val id: Long, val name: String)

data class ServiceCatalogItem(
    val id: Long,
    val originalLabel: String,
    val normalizedLabel: String,
    val mappingVersion: String,
)

enum class ImportStatus { DISCOVERED, SKIPPED, PREVIEWED, IMPORTED, FAILED, CANCELLED }

data class ImportFile(
    val id: Long,
    val filename: String,
    val pathAtImport: String,
    val sha256: String,
    val sizeBytes: Long,
    val parserVersion: String,
    val mappingVersion: String,
    val status: ImportStatus,
)

enum class ImportIssueSeverity { INFO, WARNING, ERROR }

data class ImportIssue(
    val id: Long,
    val importFileId: Long,
    val severity: ImportIssueSeverity,
    val sheetRow: String?,
    val field: String?,
    val reasonCode: String,
    val redactedValue: String,
    val message: String,
)

data class PatientSegment(
    val patientId: Long,
    val segment: String,
    val ruleVersion: String,
    val evaluationEpochMs: Long,
    val reasonCodes: List<String>,
    val supportingMetrics: Map<String, String>,
    val limitation: String?,
)

data class Campaign(
    val id: Long,
    val title: String,
    val eligibilityRule: String,
)

enum class CampaignApprovalState { DRAFT, APPROVED, REJECTED, EXPORTED }

data class CampaignDraft(
    val id: Long,
    val campaignId: Long?,
    val ruleVersion: String,
    val audienceSnapshotEpochMs: Long,
    val reasonCodes: List<String>,
    val subject: String,
    val message: String,
    val approvalState: CampaignApprovalState,
)
