package com.sonchasapps.ilfa_analitics

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ilfa.import.SqlDelightXlsImportService
import com.sonchasapps.ilfa_analitics.data.database.IlfaDatabase
import com.sonchasapps.ilfa_analitics.data.repository.SqlDelightAnalyticsRepositoryImpl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.apache.poi.hssf.usermodel.HSSFWorkbook
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals

class SqlDelightXlsImportServiceTest {
    @Test
    fun commitsRepeatedServiceLinesTransactionallyAndUpdatesExistingViews() = runBlocking {
        val directory = createTempDirectory("ilfa-import-test").toFile()
        val file = File(directory, "visit.xls")
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            IlfaDatabase.Schema.create(driver)
            HSSFWorkbook().use { workbook ->
                val sheet = workbook.createSheet("Посещения")
                val header = sheet.createRow(0)
                listOf("ФИО", "Дата", "Врач", "Телефон", "Пол", "Дата рождения", "Услуга", "Количество", "Цена", "Сумма")
                    .forEachIndexed { index, value -> header.createCell(index).setCellValue(value) }
                listOf(
                    listOf("Иванов Иван", "15.03.2024", "Доктор А", "", "м", "", "Осмотр", "1", "2000", "2000"),
                    listOf("Иванов Иван", "15.03.2024", "Доктор А", "", "м", "", "Осмотр", "2", "1000", "2000"),
                ).forEachIndexed { rowIndex, values ->
                    val row = sheet.createRow(rowIndex + 1)
                    values.forEachIndexed { column, value -> row.createCell(column).setCellValue(value) }
                }
                file.outputStream().use(workbook::write)
            }

            val database = IlfaDatabase(driver)
            val progress = SqlDelightXlsImportService(database).commit(listOf(file)).toList()

            assertEquals(1, database.patientQueries.countPatients().executeAsOne())
            assertEquals(1, database.domainPersistenceQueries.importedVisitCount().executeAsOne())
            assertEquals(2, database.domainPersistenceQueries.serviceLineCount().executeAsOne())
            assertEquals(0, progress.last().failedFiles)
            val serviceId = database.domainPersistenceQueries.serviceIdByNormalizedName("Осмотр").executeAsOne()
            val serviceRevenue = database.analyticsQueries.revenue(serviceId).executeAsOneOrNull()?.SUM
            val patientRevenue = database.patientQueries.historicalRevenue(1).executeAsOneOrNull()?.SUM
            assertEquals(4000.0, serviceRevenue)
            assertEquals(4000.0, patientRevenue)
            val analytics = SqlDelightAnalyticsRepositoryImpl(database, CoroutineScope(Dispatchers.IO))
                .clinicAnalytics()
            assertEquals(4000.0, analytics.totalRevenue)
            assertEquals(1L, analytics.visitCount)
            assertEquals(1, analytics.patientsWithVisits)
            assertEquals("2024-03", analytics.cohorts.single().month)
            assertEquals(4000.0, analytics.cohorts.single().averageRealizedLtv)
            assertEquals(3L, analytics.services.single().quantity)
            assertEquals("Доктор А", analytics.doctors.single().doctor)
            assertEquals(4000.0, analytics.doctors.single().revenue)
            assertEquals(4_000.0 / 3.0, analytics.services.single().averageUnitPrice!!, 0.001)
        } finally {
            driver.close()
            file.delete()
            directory.delete()
        }
    }
}
