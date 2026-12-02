package com.ilfa.import

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.yield
import com.sonchasapps.ilfa_analitics.domain.importing.ImportIssue
import com.sonchasapps.ilfa_analitics.domain.importing.ImportPreview
import com.sonchasapps.ilfa_analitics.domain.importing.ImportPreviewStep
import com.sonchasapps.ilfa_analitics.domain.importing.ImportProgress
import com.sonchasapps.ilfa_analitics.domain.importing.IssueSeverity
import org.apache.poi.hssf.usermodel.HSSFWorkbook
import org.apache.poi.ss.usermodel.DataFormatter
import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Instant
import java.util.Locale

data class ParsedServiceLine(
    val originalLabel: String,
    val normalizedLabel: String,
    val quantity: Int,
    val unitPriceMinor: Long?,
    val lineAmountMinor: Long?,
    val doctor: String? = null,
    val sourceRow: Int? = null,
)

data class ParsedVisit(
    val originalFullName: String,
    val normalizedFullNameKey: String,
    val visitDate: String,
    val doctor: String?,
    val phone: String?,
    val gender: String?,
    val birthDate: String?,
    val services: List<ParsedServiceLine>,
    val sourceFilename: String = "",
    val visitReference: String = "",
    val sheetName: String = "",
    val sourceRowReference: String = "",
)

class XlsImportPlanner(
    private val successfullyImportedHashes: suspend () -> Set<String> = { emptySet() },
    private val isPatientKeyKnown: suspend (String) -> Boolean = { false },
) {
    fun preview(files: List<File>): Flow<ImportProgress> = previewInternal(files)

    fun previewData(files: List<File>): Flow<ImportPreviewStep> = flow {
        val ordered = discover(files)
        val importedHashes = successfullyImportedHashes()
        var skipped = 0
        var ready = 0
        var failed = 0
        var visits = 0
        var serviceLines = 0
        var warnings = 0
        var errors = 0
        val issues = mutableListOf<ImportIssue>()
        val knownNames = mutableSetOf<String>()
        var newPatients = 0
        var existingPatients = 0

        ordered.forEachIndexed { index, file ->
            yield()
            emit(ImportPreviewStep.Progress(ImportProgress("Хеширование и проверка", index + 1, ordered.size, file.name)))
            val hash = try {
                ExcelInspector.sha256(file)
            } catch (_: Exception) {
                failed++
                errors++
                issues += ImportIssue(IssueSeverity.ERROR, null, "file", "FILE_READ_FAILED", "[файл недоступен]")
                return@forEachIndexed
            }
            if (hash in importedHashes) {
                skipped++
                return@forEachIndexed
            }
            val parsed = try {
                parseFile(file)
            } catch (_: Exception) {
                failed++
                errors++
                issues += ImportIssue(IssueSeverity.ERROR, null, "file", "WORKBOOK_PARSE_FAILED", "[не удалось прочитать книгу]")
                return@forEachIndexed
            }
            val hasErrors = parsed.issues.any { it.severity == IssueSeverity.ERROR }
            if (hasErrors) {
                failed++
                errors += parsed.issues.count { it.severity == IssueSeverity.ERROR }
            } else {
                ready++
            }
            warnings += parsed.issues.count { it.severity == IssueSeverity.WARNING }
            issues += parsed.issues.take(100)
            if (!hasErrors) {
                visits += parsed.visits.size
                parsed.visits.forEach { visit ->
                    serviceLines += visit.services.size
                    if (knownNames.add(visit.normalizedFullNameKey)) {
                        if (isPatientKeyKnown(visit.normalizedFullNameKey)) {
                            existingPatients++
                        } else {
                            newPatients++
                        }
                    }
                }
            }
        }
        emit(
            ImportPreviewStep.Ready(
                ImportPreview(
                    discovered = ordered.size,
                    skipped = skipped,
                    ready = ready,
                    failed = failed,
                    visits = visits,
                    serviceLines = serviceLines,
                    newPatients = newPatients,
                    existingPatients = existingPatients,
                    warningCount = warnings,
                    errorCount = errors,
                    issues = issues,
                ),
            ),
        )
    }.flowOn(Dispatchers.IO)

    fun discover(files: List<File>): List<File> {
        return files.asSequence()
            .flatMap { item ->
                if (item.isDirectory) item.walkTopDown()
                    .filter { it.isFile && it.extension.lowercase(Locale.US) == "xls" }
                    .iterator().asSequence()
                else if (item.isFile && item.extension.lowercase(Locale.US) == "xls") sequenceOf(item)
                else emptySequence()
            }
            .distinctBy { it.absolutePath }
            .sortedBy { it.absolutePath }
            .toList()
    }

    private fun previewInternal(files: List<File>): Flow<ImportProgress> = flow {
        val ordered = discover(files)
        ordered.forEachIndexed { index, file ->
            yield()
            emit(ImportProgress("Хеширование", index + 1, ordered.size, file.name))
        }
    }

    fun parseFile(file: File): ParsedFile {
        val issues = mutableListOf<ImportIssue>()
        val visits = mutableListOf<ParsedVisit>()
        FileInputStream(file).use { input ->
            HSSFWorkbook(input).use { workbook ->
                for (sheetIndex in 0 until workbook.numberOfSheets) {
                    val sheet = workbook.getSheetAt(sheetIndex)
                    val headerMatch = (sheet.firstRowNum..sheet.lastRowNum).firstNotNullOfOrNull { rowIndex ->
                        val layout = ExcelMappings.findLayout(readSheetHeaders(sheet, rowIndex))
                        layout?.let { rowIndex to it }
                    }
                    if (headerMatch == null) {
                        issues += ImportIssue(IssueSeverity.ERROR, sheet.sheetName, "layout", "LAYOUT_NOT_FOUND", "[маппинг не найден]")
                        continue
                    }
                    val (headerRowIndex, layout) = headerMatch
                    val headerRow = sheet.getRow(headerRowIndex) ?: continue
                    val formatter = DataFormatter(Locale("ru"))
                    val indexes = buildHeaderIndexes(headerRow, formatter, layout)
                    if (layout.metadataLabels.isNotEmpty()) {
                        parseVisitForm(file, sheet, headerRowIndex, indexes, layout, formatter, visits, issues)
                        continue
                    }
                    val fullNameIndex = indexes["fullName"]
                    val dateIndex = indexes["visitDate"]
                    val serviceIndex = indexes["service"]
                    if (fullNameIndex == null || dateIndex == null || serviceIndex == null) {
                        issues += ImportIssue(IssueSeverity.ERROR, sheet.sheetName, "layout", "REQUIRED_HEADERS_MISSING", "[обязательные заголовки]")
                        continue
                    }
                    val groupRows = (headerRowIndex + 1..sheet.lastRowNum).mapNotNull { sheet.getRow(it) }
                    var currentVisit: ParsedVisitBuilder? = null
                    for (row in groupRows) {
                        val fullName = row.getCell(fullNameIndex)?.toDisplayString(formatter).orEmpty()
                        val dateText = row.getCell(dateIndex)?.toDisplayString(formatter).orEmpty()
                        val serviceText = row.getCell(serviceIndex)?.toDisplayString(formatter).orEmpty()
                        val rowVisitDate = parseVisitDate(dateText)
                        val serviceLabel = normalizeServiceLabel(serviceText)
                        if (fullName.isBlank() || rowVisitDate == null) {
                            issues += ImportIssue(IssueSeverity.ERROR, sheet.sheetName + "!row=" + (row.rowNum + 1), "identity/date", "REQUIRED_FIELD_INVALID", "[PII скрыто]")
                            continue
                        }
                        val newVisitKey = normalizeFullNameKey(fullName) + "|" + rowVisitDate
                        val currentKey = currentVisit?.key
                        if (currentKey != newVisitKey) {
                            if (currentVisit != null) visits += currentVisit.build()
                            currentVisit = ParsedVisitBuilder(
                                key = newVisitKey,
                                originalFullName = fullName,
                                normalizedFullNameKey = normalizeFullNameKey(fullName),
                                visitDate = rowVisitDate.toString(),
                                doctor = indexes["doctor"]?.let { row.getCell(it)?.toDisplayString(formatter)?.trim()?.takeIf(String::isNotBlank) },
                                phone = indexes["phone"]?.let { row.getCell(it)?.toDisplayString(formatter)?.let(::normalizePhone) },
                                gender = indexes["gender"]?.let { row.getCell(it)?.toDisplayString(formatter)?.trim()?.takeIf(String::isNotBlank) },
                                birthDate = indexes["birthDate"]?.let { row.getCell(it)?.toDisplayString(formatter)?.trim()?.takeIf(String::isNotBlank) },
                            )
                        }
                        if (serviceLabel.isBlank()) {
                            issues += ImportIssue(IssueSeverity.WARNING, sheet.sheetName + "!row=" + (row.rowNum + 1), "service", "BLANK_SERVICE", "[пустое значение]")
                        } else {
                            val quantityText = indexes["quantity"]?.let { row.getCell(it)?.toDisplayString(formatter) }.orEmpty()
                            val quantity = quantityText.replace(",", ".").toDoubleOrNull()?.toInt() ?: 1
                            val unitPrice = indexes["unitPrice"]?.let { row.getCell(it)?.toDisplayString(formatter) }?.let(::parseDecimal)
                            val lineAmount = indexes["lineAmount"]?.let { row.getCell(it)?.toDisplayString(formatter) }?.let(::parseDecimal)
                            currentVisit?.services?.add(
                                ParsedServiceLine(
                                    serviceText.trim(),
                                    serviceLabel,
                                    quantity,
                                    unitPrice,
                                    lineAmount,
                                    sourceRow = row.rowNum + 1,
                                ),
                            )
                        }
                    }
                    if (currentVisit != null) visits += currentVisit.build()
                }
            }
        }
        return ParsedFile(visits, issues)
    }

    private fun parseVisitForm(
        file: File,
        sheet: org.apache.poi.ss.usermodel.Sheet,
        headerRowIndex: Int,
        indexes: Map<String, Int>,
        layout: ExcelMappingLayout,
        formatter: DataFormatter,
        visits: MutableList<ParsedVisit>,
        issues: MutableList<ImportIssue>,
    ) {
        val metadata = layout.metadataLabels.mapValues { (_, labels) ->
            metadataValue(sheet, headerRowIndex, labels, formatter)
        }
        val originalName = listOfNotNull(
            metadata["surname"],
            metadata["givenName"],
            metadata["patronymic"],
        ).map(String::trim).filter(String::isNotBlank).joinToString(" ")
            .ifBlank { metadata["fullName"].orEmpty().trim() }
        val visitDate = parseVisitDate(metadata["visitDate"])
        if (originalName.isBlank() || visitDate == null) {
            issues += ImportIssue(
                IssueSeverity.ERROR,
                sheet.sheetName,
                "patient/date",
                if (originalName.isBlank()) "PATIENT_NAME_MISSING" else "VISIT_DATE_INVALID",
                "[значение скрыто]",
            )
            return
        }

        val serviceIndex = indexes["service"]
        if (serviceIndex == null) {
            issues += ImportIssue(IssueSeverity.ERROR, sheet.sheetName, "service", "SERVICE_COLUMN_MISSING", "[заголовок не найден]")
            return
        }
        val services = mutableListOf<ParsedServiceLine>()
        for (rowIndex in headerRowIndex + 1..sheet.lastRowNum) {
            val row = sheet.getRow(rowIndex) ?: continue
            val serviceText = row.getCell(serviceIndex)?.toDisplayString(formatter)?.trim().orEmpty()
            if (serviceText.isBlank()) continue
            if (ExcelMappings.normalizeHeader(serviceText) ==
                ExcelMappings.normalizeHeader(layout.headers["service"].orEmpty())
            ) {
                issues += ImportIssue(IssueSeverity.INFO, "${sheet.sheetName}!row=${rowIndex + 1}", "service", "REPEATED_HEADER_SKIPPED", "[повтор заголовка]")
                continue
            }
            val quantityText = indexes["quantity"]?.let { row.getCell(it)?.toDisplayString(formatter) }.orEmpty()
            val quantity = quantityText.replace(',', '.').toBigDecimalOrNull()
                ?.takeIf { it.scale() <= 0 || it.stripTrailingZeros().scale() <= 0 }
                ?.toInt()
                ?.takeIf { it > 0 }
            if (quantity == null) {
                issues += ImportIssue(IssueSeverity.WARNING, "${sheet.sheetName}!row=${rowIndex + 1}", "quantity", "QUANTITY_INVALID_DEFAULTED", "[число скрыто]")
            }
            val unitPrice = indexes["unitPrice"]?.let { row.getCell(it)?.toDisplayString(formatter) }?.let(::parseDecimal)
            val lineAmount = indexes["lineAmount"]?.let { row.getCell(it)?.toDisplayString(formatter) }?.let(::parseDecimal)
            if (lineAmount == null) {
                issues += ImportIssue(IssueSeverity.WARNING, "${sheet.sheetName}!row=${rowIndex + 1}", "lineAmount", "AMOUNT_MISSING_OR_INVALID", "[сумма скрыта]")
            }
            val doctor = indexes["doctor"]?.let { row.getCell(it)?.toDisplayString(formatter)?.trim()?.takeIf(String::isNotBlank) }
            services += ParsedServiceLine(
                originalLabel = serviceText,
                normalizedLabel = normalizeServiceLabel(serviceText),
                quantity = quantity ?: 1,
                unitPriceMinor = unitPrice,
                lineAmountMinor = lineAmount,
                doctor = doctor,
                sourceRow = rowIndex + 1,
            )
        }
        if (services.isEmpty()) {
            issues += ImportIssue(IssueSeverity.ERROR, sheet.sheetName, "service", "NO_SERVICE_LINES", "[услуги не найдены]")
            return
        }
        val visitKey = visitReference(file)
        visits += ParsedVisit(
            originalFullName = originalName,
            normalizedFullNameKey = normalizeFullNameKey(originalName),
            visitDate = visitDate.toString(),
            doctor = services.firstNotNullOfOrNull { it.doctor },
            phone = metadata["phone"]?.let(::normalizePhone)?.takeIf(String::isNotBlank),
            gender = metadata["gender"]?.trim()?.takeIf(String::isNotBlank),
            birthDate = metadata["birthDate"]?.let(::parseVisitDate)?.toString(),
            services = services,
            sourceFilename = file.name,
            visitReference = visitKey,
            sheetName = sheet.sheetName,
            sourceRowReference = "header=${headerRowIndex + 1}",
        )
    }

    private fun metadataValue(
        sheet: org.apache.poi.ss.usermodel.Sheet,
        endRow: Int,
        aliases: List<String>,
        formatter: DataFormatter,
    ): String? {
        val normalizedAliases = aliases.map(ExcelMappings::normalizeHeader).sortedByDescending(String::length)
        for (rowIndex in sheet.firstRowNum until endRow) {
            val row = sheet.getRow(rowIndex) ?: continue
            for (column in row.firstCellNum until row.lastCellNum) {
                val cell = row.getCell(column) ?: continue
                val raw = cell.toDisplayString(formatter).trim()
                val normalized = ExcelMappings.normalizeHeader(raw).trimEnd(':', '-', ' ')
                val alias = normalizedAliases.firstOrNull { candidate ->
                    normalized == candidate || normalized.startsWith("$candidate ") ||
                        normalized.startsWith("$candidate:") || normalized.startsWith("$candidate-")
                } ?: continue
                val suffix = raw.drop(alias.length).trimStart(':', '-', ' ')
                if (suffix.isNotBlank()) return suffix
                val adjacent = (column + 1 until row.lastCellNum)
                    .mapNotNull { row.getCell(it)?.toDisplayString(formatter)?.trim()?.takeIf(String::isNotBlank) }
                    .firstOrNull { ExcelMappings.normalizeHeader(it) !in normalizedAliases }
                if (adjacent != null) return adjacent
                if (normalized == alias) continue
            }
        }
        return null
    }

    private fun visitReference(file: File): String =
        Regex("""(?i)визит\s*№?\s*(\d+)""").find(file.name)?.groupValues?.get(1)
            ?: file.nameWithoutExtension

    private fun buildHeaderIndexes(
        row: org.apache.poi.ss.usermodel.Row,
        formatter: DataFormatter,
        layout: ExcelMappingLayout,
    ): Map<String, Int> {
        val mapped = mutableMapOf<String, Int>()
        for (column in row.firstCellNum until row.lastCellNum) {
            val header = row.getCell(column)?.toDisplayString(formatter)?.trim().orEmpty()
            val normalized = ExcelMappings.normalizeHeader(header)
            layout.headers.forEach { (field, configuredHeader) ->
                if (normalized == ExcelMappings.normalizeHeader(configuredHeader)) mapped[field] = column
            }
        }
        return mapped
    }

    private data class ParsedVisitBuilder(
        val key: String,
        val originalFullName: String,
        val normalizedFullNameKey: String,
        val visitDate: String,
        val doctor: String?,
        val phone: String?,
        val gender: String?,
        val birthDate: String?,
        val services: MutableList<ParsedServiceLine> = mutableListOf(),
    ) {
        fun build() = ParsedVisit(originalFullName, normalizedFullNameKey, visitDate, doctor, phone, gender, birthDate, services.toList())
    }

    data class ParsedFile(val visits: List<ParsedVisit>, val issues: List<ImportIssue>)
}

