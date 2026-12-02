package com.sonchasapps.ilfa_analitics

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ilfa.database.JvmDatabaseDriverFactory
import com.ilfa.import.SqlDelightXlsImportService
import com.sonchasapps.ilfa_analitics.data.database.IlfaDatabase
import com.sonchasapps.ilfa_analitics.data.repository.SqlDelightAnalyticsRepositoryImpl
import com.sonchasapps.ilfa_analitics.data.repository.SqlDelightCustomersRepositoryImpl
import com.sonchasapps.ilfa_analitics.data.repository.SqlDelightMarketingRepositoryImpl
import com.sonchasapps.ilfa_analitics.domain.analytics.AnalyticsPeriod
import com.sonchasapps.ilfa_analitics.domain.analytics.ClinicAnalyticsCalculator
import com.sonchasapps.ilfa_analitics.domain.analytics.ClinicMonth
import com.sonchasapps.ilfa_analitics.domain.analytics.PatientAnalyticsInput
import com.sonchasapps.ilfa_analitics.domain.analytics.PatientCategoryFilter
import com.sonchasapps.ilfa_analitics.domain.marketing.CustomStrategyInput
import com.sonchasapps.ilfa_analitics.llm.prompt.MarketingPrompts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.apache.poi.hssf.usermodel.HSSFWorkbook
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MarketingAndAnalyticsIntegrationTest {

    @Test
    fun seedsMarketingStrategiesCalculatesAudiencesAndSupportsCustomStrategyAndExport() = runBlocking {
        val dir = createTempDirectory("ilfa-mkt-test").toFile()
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            IlfaDatabase.Schema.create(driver)
            val files = listOf(
                writeVisitXls(dir, "v1.xls", "Иванова Анна", "2024-01-10", "Имплантация зуба", "1", "45000", "45000", "79001112233"),
                writeVisitXls(dir, "v2.xls", "Иванова Анна", "2024-06-15", "Профессиональная гигиена", "1", "4500", "4500", "79001112233"),
                writeVisitXls(dir, "v3.xls", "Петров Олег", "2024-02-05", "Удаление зуба", "1", "6000", "6000", ""),
                writeVisitXls(dir, "v4.xls", "Сидорова Мария", "2024-03-12", "Профессиональная гигиена", "1", "4000", "4000", "79009998877"),
            )
            val db = IlfaDatabase(driver)
            SqlDelightXlsImportService(db).commit(files).toList()

            val scope = CoroutineScope(Dispatchers.IO)
            val marketingRepo = SqlDelightMarketingRepositoryImpl(db, scope)
            val strategies = marketingRepo.strategies()
            assertEquals(6, strategies.size)

            val implants = strategies.first { it.strategyKey == "implants_12m" }
            assertEquals(1, implants.audienceSize)

            val regular = strategies.first { it.strategyKey == "regular_care" }
            assertEquals(1, regular.audienceSize)

            val incomplete = strategies.first { it.strategyKey == "incomplete_treatment" }
            assertEquals(1, incomplete.audienceSize)

            val detail = marketingRepo.detail(implants.id)
            assertEquals(1, detail.audienceSize)
            assertTrue(detail.baselineProjection.size == 3)
            assertTrue(detail.scenarioProjection.size == 3)
            assertEquals(100, detail.channelStats.first { it.label == "Телефон указан" }.sharePercent)

            val customCount = marketingRepo.previewAudienceSize("гигиен", minVisits = 1, minRecencyDays = 0)
            assertEquals(2, customCount)

            val customId = marketingRepo.createCustomStrategy(
                CustomStrategyInput(
                    title = "Повторная гигиена",
                    subtitle = "Напоминание о чистке",
                    rationale = "Тест",
                    serviceKeyword = "гигиен",
                    minVisits = 1,
                    minRecencyDays = 0,
                    recommendedMessage = "Приглашаем на гигиену",
                )
            )
            assertFailsWith<IllegalStateException> {
                marketingRepo.exportApprovedCampaignCsv(customId)
            }
            marketingRepo.approve(customId)
            marketingRepo.saveDraft(customId, "Обновлённый текст — требует повторной проверки")
            assertFailsWith<IllegalStateException> {
                marketingRepo.exportApprovedCampaignCsv(customId)
            }
            marketingRepo.approve(customId)
            val csv = marketingRepo.exportApprovedCampaignCsv(customId)
            assertTrue(csv.contains("Иванова Анна"))
            assertTrue(csv.contains("Сидорова Мария"))

            val analyticsRepo = SqlDelightAnalyticsRepositoryImpl(db, scope)
            val allClinic = analyticsRepo.clinicAnalytics(AnalyticsPeriod.ALL)
            assertEquals(4L, allClinic.visitCount)
            assertEquals(3, allClinic.patientsWithVisits)
            assertTrue(allClinic.rfmTiers.sumOf { it.patientCount } == 3)

            val monthClinic = analyticsRepo.clinicAnalytics(AnalyticsPeriod.MONTH)
            assertEquals(1L, monthClinic.visitCount)

            val incompleteFiltered = analyticsRepo.clinicAnalytics(AnalyticsPeriod.ALL, PatientCategoryFilter.INCOMPLETE)
            assertEquals(1, incompleteFiltered.patientsWithVisits)
            assertEquals(1L, incompleteFiltered.visitCount)

            val promptReq = MarketingPrompts.buildStrategyDraftRequest(
                strategyTitle = implants.title,
                strategySubtitle = implants.subtitle,
                eligibilityRule = detail.eligibilityRule,
                audienceSize = detail.audienceSize,
            )
            assertTrue(promptReq.systemPrompt!!.contains("[Вход]"))
            assertTrue(promptReq.systemPrompt!!.contains("[Ответ]"))

            val hygieneService = analyticsRepo.services().first { it.name == "Профессиональная гигиена" }
            val snap = analyticsRepo.snapshot(hygieneService.id, AnalyticsPeriod.ALL)
            assertEquals(2L, snap.totalQuantity)
            assertEquals(2, snap.distribution.size)

            val customersRepo = SqlDelightCustomersRepositoryImpl(db, scope)
            val allPatients = customersRepo.patients()
            assertTrue(allPatients.all { it.segment.isNotBlank() })
            val annaId = allPatients.first { it.fullName.contains("Иванова") }.id
            val annaProfile = customersRepo.profile(annaId)
            assertEquals("Неактивен 365+ дн.", annaProfile.segment)
            assertNotNull(annaProfile.averageIntervalDays)
            assertEquals("implants_12m", annaProfile.recommendedStrategyKey)
        } finally {
            driver.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun calculatesTwelveMonthSeasonalityAndDatabaseFactoryUpgradeSafely() = runBlocking {
        val months = (1..12).map { m ->
            ClinicMonth("2024-%02d".format(m), revenue = 1000.0 * m, visits = m.toLong(), validAmountVisitCount = m.toLong())
        }
        val analytics = ClinicAnalyticsCalculator.calculate(
            patients = listOf(
                PatientAnalyticsInput(1, 2, 2, 78_000.0, 20, "2024-01", potentiallyIncompleteTreatment = false),
            ),
            months = months,
            services = emptyList(),
            doctors = emptyList(),
            evaluationDate = "2025-01-15",
        )
        assertTrue(analytics.seasonalityAvailable)
        assertEquals(12, analytics.seasonalityMonths.size)
        assertTrue(analytics.seasonalityMonths.last().seasonalityIndex > analytics.seasonalityMonths.first().seasonalityIndex)

        val tempDir = createTempDirectory("ilfa-db-upgrade").toFile()
        val dbFile = File(tempDir, "legacy.db").toPath()
        try {
            val factory = JvmDatabaseDriverFactory { dbFile }
            val opened1 = factory.openOrCreate()
            opened1.driver.close()
            val opened2 = factory.openOrCreate()
            assertTrue(opened2.foreignKeysEnabled)
            opened2.driver.close()
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun writeVisitXls(
        dir: File,
        filename: String,
        fullName: String,
        isoDate: String,
        service: String,
        qty: String,
        price: String,
        amount: String,
        phone: String,
    ): File {
        val file = File(dir, filename)
        HSSFWorkbook().use { wb ->
            val sheet = wb.createSheet("Посещения")
            val header = sheet.createRow(0)
            listOf("ФИО", "Дата", "Врач", "Телефон", "Пол", "Дата рождения", "Услуга", "Количество", "Цена", "Сумма")
                .forEachIndexed { idx, h -> header.createCell(idx).setCellValue(h) }
            val row = sheet.createRow(1)
            listOf(fullName, isoDate, "Иванова А.С.", phone, "Ж", "", service, qty, price, amount)
                .forEachIndexed { idx, v -> row.createCell(idx).setCellValue(v) }
            file.outputStream().use(wb::write)
        }
        return file
    }
}
