package com.sonchasapps.ilfa_analitics

import com.sonchasapps.ilfa_analitics.domain.importing.ImportPreviewStep
import com.ilfa.import.XlsImportPlanner
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.apache.poi.hssf.usermodel.HSSFWorkbook
import kotlin.test.Test
import kotlin.test.assertEquals

class VisitFormParserTest {
    @Test
    fun parsesVisitMetadataAndMultipleServiceRowsFromObservedFormLayout() = runBlocking {
        val file = kotlin.io.path.createTempFile(suffix = ".xls").toFile()
        HSSFWorkbook().use { workbook ->
            val sheet = workbook.createSheet("Лист1")
            sheet.createRow(0).createCell(0).setCellValue("№")
            sheet.getRow(0).createCell(1).setCellValue(1042.0)
            sheet.createRow(1).apply {
                createCell(0).setCellValue("Дата визита:")
                createCell(1).setCellValue("15.03.2024")
            }
            sheet.createRow(3).apply {
                createCell(0).setCellValue("Фамилия")
                createCell(1).setCellValue("Тестовая")
            }
            sheet.createRow(4).apply {
                createCell(0).setCellValue("Имя")
                createCell(1).setCellValue("Анна")
            }
            sheet.createRow(5).apply {
                createCell(0).setCellValue("Пол")
                createCell(1).setCellValue("Ж")
            }
            val headers = sheet.createRow(11)
            listOf("Наименование", "Врач", "Количество", "Цена", "Сумма")
                .forEachIndexed { index, value -> headers.createCell(index).setCellValue(value) }
            listOf(
                listOf("Осмотр", "Врач A", "1", "1000", "1000"),
                listOf("Профилактическая чистка", "Врач A", "1", "2500", "2500"),
            ).forEachIndexed { rowIndex, values ->
                val row = sheet.createRow(12 + rowIndex)
                values.forEachIndexed { column, value ->
                    if (column < 2) row.createCell(column).setCellValue(value)
                    else row.createCell(column).setCellValue(value.toDouble())
                }
            }
            file.outputStream().use(workbook::write)
        }

        val preview = XlsImportPlanner().previewData(listOf(file)).toList()
            .filterIsInstance<ImportPreviewStep.Ready>().single().preview
        assertEquals(1, preview.ready)
        assertEquals(1, preview.visits)
        assertEquals(2, preview.serviceLines)
        assertEquals(0, preview.errorCount)
        assertEquals(0, preview.warningCount)
        file.delete()
    }

}
