package com.ilfa.import

import kotlinx.serialization.Serializable
import org.apache.poi.hssf.usermodel.HSSFWorkbook
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.DateUtil
import org.apache.poi.ss.usermodel.FormulaError
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.ss.usermodel.Workbook
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Serializable
data class ExcelMappingLayout(
    val id: String,
    val version: Int,
    val sheetName: String? = null,
    val headers: Map<String, String>,
    val metadataLabels: Map<String, List<String>> = emptyMap(),
)

@Serializable
data class ExcelMappingConfig(
    val version: Int,
    val layouts: List<ExcelMappingLayout>,
)

object ExcelMappings {
    val config = ExcelMappingConfig(
        version = 2,
        layouts = listOf(
            ExcelMappingLayout(
                id = "header-table-v1",
                version = 1,
                headers = mapOf(
                    "fullName" to "ФИО",
                    "visitDate" to "Дата",
                    "doctor" to "Врач",
                    "phone" to "Телефон",
                    "gender" to "Пол",
                    "birthDate" to "Дата рождения",
                    "service" to "Услуга",
                    "quantity" to "Количество",
                    "unitPrice" to "Цена",
                    "lineAmount" to "Сумма",
                ),
            ),
            ExcelMappingLayout(
                id = "ilfa-visit-form-v1",
                version = 1,
                sheetName = "Лист1",
                headers = mapOf(
                    "service" to "Наименование",
                    "doctor" to "Врач",
                    "quantity" to "Количество",
                    "unitPrice" to "Цена",
                    "lineAmount" to "Сумма",
                ),
                metadataLabels = mapOf(
                    "visitDate" to listOf("Дата", "Дата визита", "Дата приема", "Дата приёма"),
                    "surname" to listOf("Фамилия", "Фамилия пациента"),
                    "givenName" to listOf("Имя", "Имя пациента"),
                    "patronymic" to listOf("Отчество", "Отчество пациента"),
                    "fullName" to listOf("ФИО", "Пациент", "Клиент"),
                    "phone" to listOf("Телефон", "Мобильный телефон", "Мобильный"),
                    "gender" to listOf("Пол"),
                    "birthDate" to listOf("Дата рождения", "День рождения", "Дата рожд."),
                ),
            ),
        ),
    )

    fun findLayout(sheetHeaders: Set<String>): ExcelMappingLayout? {
        val normalizedHeaders = sheetHeaders.map(::normalizeHeader).toSet()
        return config.layouts.firstOrNull { layout ->
            if (layout.metadataLabels.isNotEmpty()) {
                listOf("service", "quantity", "unitPrice", "lineAmount")
                    .all { field ->
                        normalizeHeader(layout.headers[field].orEmpty()) in normalizedHeaders
                    }
            } else {
            val identity = normalizeHeader(layout.headers["fullName"].orEmpty())
            val date = normalizeHeader(layout.headers["visitDate"].orEmpty())
            val service = normalizeHeader(layout.headers["service"].orEmpty())
            identity in normalizedHeaders && date in normalizedHeaders && service in normalizedHeaders
            }
        }
    }

    fun normalizeHeader(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC).trim().lowercase(Locale("ru")).replace(Regex("\\s+"), " ")
}

data class WorkbookInspection(
    val filename: String,
    val sha256: String,
    val sheets: List<SheetInspection>,
)

data class SheetInspection(
    val name: String,
    val firstRow: Int,
    val lastRow: Int,
    val headerCandidates: List<Int>,
    val mergedCells: Int,
    val redactedCellTypes: Map<String, Int>,
)

object ExcelInspector {
    fun inspect(file: File): WorkbookInspection {
        require(file.extension.lowercase(Locale.US) == "xls") { "Ожидается legacy XLS" }
        FileInputStream(file).use { input ->
            HSSFWorkbook(input).use { workbook ->
                val sheets = (0 until workbook.numberOfSheets).map { index ->
                    val sheet = workbook.getSheetAt(index)
                    val candidates = mutableListOf<Int>()
                    val types = mutableMapOf<String, Int>()
                    for (rowIndex in sheet.firstRowNum..sheet.lastRowNum) {
                        val row = sheet.getRow(rowIndex) ?: continue
                        val textCount = row.filter { it.cellType == CellType.STRING }.count()
                        val nonBlank = row.filter { it.toDisplayString(DataFormatter(Locale("ru"))).isNotBlank() }
                            .count()
                        if (textCount > 0 && nonBlank >= 2) candidates += rowIndex
                        row.forEach { cell ->
                            val key = cell.cellType.name
                            types[key] = types.getOrDefault(key, 0) + 1
                        }
                    }
                    SheetInspection(
                        name = sheet.sheetName,
                        firstRow = sheet.firstRowNum,
                        lastRow = sheet.lastRowNum,
                        headerCandidates = candidates.take(10),
                        mergedCells = sheet.mergedRegions.size,
                        redactedCellTypes = types,
                    )
                }
                return WorkbookInspection(file.name, sha256(file), sheets)
            }
        }
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileChannel.open(file.toPath(), StandardOpenOption.READ).use { channel ->
            val buffer = ByteBuffer.allocate(1024 * 1024)
            while (channel.read(buffer) != -1) {
                buffer.flip()
                while (buffer.hasRemaining()) digest.update(buffer)
                buffer.clear()
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

fun normalizeFullNameKey(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKC)
        .trim()
        .replace(Regex("\\s+"), " ")
        .lowercase(Locale("ru"))

fun normalizeServiceLabel(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKC)
        .trim()
        .replace(Regex("\\s+"), " ")

fun normalizePhone(value: String): String =
    value.filter(Char::isDigit).ifBlank { "" }

fun parseVisitDate(value: String?): LocalDate? {
    if (value.isNullOrBlank()) return null
    val normalized = value.trim()
    for (pattern in listOf("dd.MM.yyyy", "yyyy-MM-dd", "dd/MM/yyyy", "d.M.yyyy")) {
        try {
            return LocalDate.parse(normalized, DateTimeFormatter.ofPattern(pattern, Locale("ru")))
        } catch (_: Exception) {
        }
    }
    return null
}

fun parseDecimal(value: String?): Long? {
    if (value.isNullOrBlank()) return null
    val normalized = value.trim().replace("\u00a0", "").replace(" ", "")
        .replace(Regex("[^0-9,.-]"), "")
    val decimal = if (normalized.count { it == ',' } == 1 && !normalized.contains('.')) {
        normalized.replace(',', '.')
    } else normalized.replace(",", "")
    val rubles = decimal.toBigDecimalOrNull() ?: return null
    return rubles.movePointRight(2).toLongExactOrNull()
}

private fun java.math.BigDecimal.toLongExactOrNull(): Long? = try {
    val exact = this.setScale(0, java.math.RoundingMode.UNNECESSARY)
    exact.longValueExact()
} catch (_: ArithmeticException) {
    null
}

fun readSheetHeaders(sheet: org.apache.poi.ss.usermodel.Sheet, rowIndex: Int): Set<String> {
    val row = sheet.getRow(rowIndex) ?: return emptySet()
    val formatter = DataFormatter(Locale("ru"))
    return (row.firstCellNum until row.lastCellNum)
        .mapNotNull { index ->
            row.getCell(index)?.toDisplayString(formatter)?.takeIf { it.isNotBlank() }
        }
        .toSet()
}

fun Cell.toDisplayString(formatter: DataFormatter): String = when (cellType) {
    CellType.STRING -> stringCellValue
    CellType.NUMERIC -> if (DateUtil.isCellDateFormatted(this)) formatter.formatCellValue(this) else formatter.formatCellValue(this)
    CellType.BOOLEAN -> booleanCellValue.toString()
    CellType.FORMULA -> formatter.formatCellValue(this)
    CellType.ERROR -> "ОШИБКА_${errorCellValue}"
    else -> ""
}

fun Workbook.openRow(row: Row, headerIndexes: Map<String, Int>): Map<String, String> {
    val formatter = DataFormatter(Locale("ru"))
    return headerIndexes.mapValues { (_, column) ->
        row.getCell(column)?.toDisplayString(formatter).orEmpty()
    }
}

