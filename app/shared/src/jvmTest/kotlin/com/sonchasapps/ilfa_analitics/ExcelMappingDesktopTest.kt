package com.sonchasapps.ilfa_analitics

import com.ilfa.import.ExcelMappings
import com.ilfa.import.readSheetHeaders
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertEquals
import org.apache.poi.hssf.usermodel.HSSFWorkbook
import java.io.File
import com.sonchasapps.ilfa_analitics.domain.importing.ImportPreviewStep
import com.ilfa.import.XlsImportPlanner
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking

class ExcelMappingDesktopTest {
    @Test
    fun syntheticLegacyWorkbookMatchesDefaultHeaderLayout() {
        HSSFWorkbook().use { workbook ->
            val sheet = workbook.createSheet("Посещения")
            val header = sheet.createRow(0)
            listOf("ФИО", "Дата", "Врач", "Телефон", "Пол", "Дата рождения", "Услуга", "Количество", "Цена", "Сумма")
                .forEachIndexed { index, value -> header.createCell(index).setCellValue(value) }

            val headers = readSheetHeaders(sheet, 0)
            assertNotNull(ExcelMappings.findLayout(headers))
        }
    }

    @Test
    fun incompleteLayoutDoesNotGetSilentlyMatched() {
        assertNull(ExcelMappings.findLayout(setOf("ФИО", "Дата")))
    }

    @Test
    fun previewGroupsRepeatedServiceRowsAndSkipsHashDuplicate() = runBlocking {
        val file = kotlin.io.path.createTempFile(suffix = ".xls").toFile()
        HSSFWorkbook().use { workbook ->
            val sheet = workbook.createSheet("Посещения")
            val header = sheet.createRow(0)
            listOf("ФИО", "Дата", "Врач", "Телефон", "Пол", "Дата рождения", "Услуга", "Количество", "Цена", "Сумма")
                .forEachIndexed { index, value -> header.createCell(index).setCellValue(value) }
            val row = sheet.createRow(1)
            listOf("Иванов Иван", "15.03.2024", "Доктор А", "+7 999", "м", "", "Чистка", "1", "2500", "2500")
                .forEachIndexed { index, value -> row.createCell(index).setCellValue(value) }
            val second = sheet.createRow(2)
            listOf("Иванов Иван", "15.03.2024", "Доктор А", "+7 999", "м", "", "Осмотр", "1", "1000", "1000")
                .forEachIndexed { index, value -> second.createCell(index).setCellValue(value) }
            file.outputStream().use(workbook::write)
        }

        val hash = com.ilfa.import.ExcelInspector.sha256(file)
        val fresh = XlsImportPlanner(successfullyImportedHashes = { emptySet() }).previewData(listOf(file)).toList()
            .filterIsInstance<ImportPreviewStep.Ready>().single().preview
        assertEquals(1, fresh.ready)
        assertEquals(1, fresh.visits)
        assertEquals(2, fresh.serviceLines)

        val duplicate = XlsImportPlanner(successfullyImportedHashes = { setOf(hash) }).previewData(listOf(file)).toList()
            .filterIsInstance<ImportPreviewStep.Ready>().single().preview
        assertEquals(1, duplicate.discovered)
        assertEquals(1, duplicate.skipped)
        file.delete()
    }
}
