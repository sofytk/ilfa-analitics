package com.ilfa.import

import com.sonchasapps.ilfa_analitics.data.database.IlfaDatabase
import com.sonchasapps.ilfa_analitics.domain.importing.ImportPreviewStep
import com.sonchasapps.ilfa_analitics.domain.importing.ImportProgress
import com.sonchasapps.ilfa_analitics.domain.importing.IssueSeverity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.yield
import java.io.File
import java.time.Instant

data class ImportCommitSummary(
    val importedFiles: Int,
    val skippedFiles: Int,
    val failedFiles: Int,
    val importedVisits: Int,
    val importedServiceLines: Int,
)

class SqlDelightXlsImportService(
    private val database: IlfaDatabase,
    private val parserVersion: String = "hssf-parser-v2",
    private val mappingVersion: String = "ilfa-visit-form-v1",
) {
    private val queries get() = database.domainPersistenceQueries

    fun preview(files: List<File>): Flow<ImportPreviewStep> = XlsImportPlanner(
        successfullyImportedHashes = {
            queries.selectSuccessfulHashes().executeAsList().toSet()
        },
        isPatientKeyKnown = { key ->
            queries.patientIdByNameKey(key).executeAsOneOrNull() != null
        },
    ).previewData(files)

    fun commit(files: List<File>): Flow<ImportProgress> = flow {
        val planner = XlsImportPlanner()
        val ordered = planner.discover(files)
        var importedFiles = 0
        var skippedFiles = 0
        var failedFiles = 0
        var importedVisits = 0
        var importedServiceLines = 0

        ordered.forEachIndexed { index, file ->
            yield()
            emit(ImportProgress("Импорт файла", index + 1, ordered.size, file.name))
            val hash = try {
                ExcelInspector.sha256(file)
            } catch (_: Exception) {
                failedFiles++
                return@forEachIndexed
            }
            if (queries.findSuccessfulImport(hash, parserVersion, mappingVersion).executeAsOneOrNull() != null) {
                skippedFiles++
                return@forEachIndexed
            }

            val parsed = try {
                planner.parseFile(file)
            } catch (_: Exception) {
                failedFiles++
                return@forEachIndexed
            }
            val containsErrors = parsed.issues.any { it.severity == IssueSeverity.ERROR }
            val fileSize = file.length()
            try {
                database.transaction {
                    val previousImportId = queries
                        .selectImportFileId(hash, parserVersion, mappingVersion)
                        .executeAsOneOrNull()
                    queries.insertImportFile(
                        filename = file.name,
                        path_at_import = file.absolutePath,
                        sha256 = hash,
                        size_bytes = fileSize,
                        parser_version = parserVersion,
                        mapping_version = mappingVersion,
                        discovered_at_epoch_ms = System.currentTimeMillis(),
                    )
                    val importId = queries.selectImportFileId(hash, parserVersion, mappingVersion).executeAsOne()
                    if (previousImportId != null) {
                        queries.resetImportFileForRetry(importId)
                        queries.deleteImportIssuesByFile(importId)
                    }
                    parsed.issues.forEach { issue ->
                        queries.insertImportIssue(
                            import_file_id = importId,
                            severity = issue.severity.name,
                            sheet_row = issue.sheetRow,
                            field_name = issue.field,
                            reason_code = issue.code,
                            redacted_value = issue.redactedExample,
                            message = issue.code,
                        )
                    }
                    if (containsErrors) {
                        queries.failImportFile(
                            completed_at_epoch_ms = System.currentTimeMillis(),
                            rejected_count = 1,
                            id = importId,
                        )
                    } else {
                        parsed.visits.forEach { visit ->
                            var patientId = queries.patientIdByNameKey(visit.normalizedFullNameKey).executeAsOneOrNull()
                            if (patientId == null) {
                                val nameParts = visit.originalFullName.trim().split(Regex("\\s+"))
                                queries.insertPatient(
                                    surname = nameParts.firstOrNull().orEmpty().ifBlank { "Не указано" },
                                    name = nameParts.getOrNull(1).orEmpty(),
                                    patronymic = nameParts.drop(2).joinToString(" ").ifBlank { null },
                                    date_of_birth = visit.birthDate,
                                    gender = visit.gender,
                                    phone = visit.phone,
                                )
                                patientId = queries.lastInsertedRowId().executeAsOne()
                                queries.insertPatientIdentity(
                                    patient_id = patientId,
                                    normalized_full_name_key = visit.normalizedFullNameKey,
                                    original_full_name = visit.originalFullName,
                                )
                            }

                            queries.insertVisit(
                                patient_id = patientId,
                                visit_date = visit.visitDate,
                                doctor = visit.doctor,
                                amount = visit.services.map { it.lineAmountMinor }
                                    .takeIf { amounts -> amounts.all { it != null } }
                                    ?.sumValidAmountsMinor()
                                    ?.div(100.0),
                            )
                            val visitId = queries.lastInsertedRowId().executeAsOne()
                            queries.insertVisitProvenance(
                                visit_id = visitId,
                                import_file_id = importId,
                                visit_reference = visit.visitReference,
                                sheet_name = visit.sheetName,
                                sheet_row_reference = visit.sourceRowReference,
                                parser_version = parserVersion,
                                mapping_version = mappingVersion,
                            )
                            val serviceAmounts = mutableMapOf<Long, MutableList<Long?>>()
                            visit.services.forEach { line ->
                                var serviceId = queries.serviceIdByNormalizedName(line.normalizedLabel).executeAsOneOrNull()
                                if (serviceId == null) {
                                    database.serviceQueries.insertService(
                                        name = line.normalizedLabel,
                                        category = null,
                                        price = line.unitPriceMinor?.div(100.0),
                                        cost = null,
                                    )
                                    serviceId = queries.serviceIdByNormalizedName(line.normalizedLabel).executeAsOne()
                                }
                                queries.insertServiceLine(
                                    visit_id = visitId,
                                    service_id = serviceId,
                                    source_row = (line.sourceRow ?: 0).toLong(),
                                    original_label = line.originalLabel,
                                    normalized_label = line.normalizedLabel,
                                    quantity = line.quantity.toLong(),
                                    unit_price_minor = line.unitPriceMinor,
                                    line_amount_minor = line.lineAmountMinor,
                                    doctor = line.doctor,
                                )
                                serviceAmounts.getOrPut(serviceId) { mutableListOf() } += line.lineAmountMinor
                            }
                            serviceAmounts.forEach { (serviceId, amounts) ->
                                queries.insertLegacyVisitService(
                                    visit_id = visitId,
                                    service_id = serviceId,
                                    amount = amounts.takeIf { values -> values.all { it != null } }
                                        ?.sumValidAmountsMinor()
                                        ?.div(100.0),
                                )
                            }
                        }
                        queries.completeImportFile(
                            completed_at_epoch_ms = System.currentTimeMillis(),
                            imported_count = parsed.visits.size.toLong(),
                            rejected_count = 0,
                            warning_count = parsed.issues.count { it.severity == IssueSeverity.WARNING }.toLong(),
                            id = importId,
                        )
                    }
                }
                if (containsErrors) {
                    failedFiles++
                } else {
                    importedFiles++
                    importedVisits += parsed.visits.size
                    importedServiceLines += parsed.visits.sumOf { it.services.size }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Exception) {
                failedFiles++
                database.transaction {
                    queries.insertImportFile(
                        filename = file.name,
                        path_at_import = file.absolutePath,
                        sha256 = hash,
                        size_bytes = fileSize,
                        parser_version = parserVersion,
                        mapping_version = mappingVersion,
                        discovered_at_epoch_ms = System.currentTimeMillis(),
                    )
                    val failedId = queries.selectImportFileId(hash, parserVersion, mappingVersion).executeAsOne()
                    queries.resetImportFileForRetry(failedId)
                    queries.deleteImportIssuesByFile(failedId)
                    queries.insertImportIssue(
                        import_file_id = failedId,
                        severity = IssueSeverity.ERROR.name,
                        sheet_row = null,
                        field_name = "persistence",
                        reason_code = "FILE_TRANSACTION_FAILED",
                        redacted_value = "[сохранение отменено]",
                        message = "FILE_TRANSACTION_FAILED",
                    )
                    queries.failImportFile(
                        completed_at_epoch_ms = System.currentTimeMillis(),
                        rejected_count = 1,
                        id = failedId,
                    )
                }
            }
        }
        emit(
            ImportProgress(
                phase = "Импорт завершён: загружено $importedFiles, пропущено $skippedFiles, ошибок $failedFiles",
                processed = ordered.size,
                total = ordered.size,
                completed = true,
                importedFiles = importedFiles,
                skippedFiles = skippedFiles,
                failedFiles = failedFiles,
            ),
        )
    }.flowOn(Dispatchers.IO)

    fun summary(
        importedFiles: Int,
        skippedFiles: Int,
        failedFiles: Int,
        importedVisits: Int,
        importedServiceLines: Int,
    ) = ImportCommitSummary(importedFiles, skippedFiles, failedFiles, importedVisits, importedServiceLines)

    private fun List<Long?>.sumValidAmountsMinor(): Long = filterNotNull().sum()
}
