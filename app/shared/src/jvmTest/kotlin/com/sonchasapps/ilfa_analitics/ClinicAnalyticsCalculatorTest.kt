package com.sonchasapps.ilfa_analitics

import com.sonchasapps.ilfa_analitics.domain.analytics.ClinicAnalyticsCalculator
import com.sonchasapps.ilfa_analitics.domain.analytics.ClinicMonth
import com.sonchasapps.ilfa_analitics.domain.analytics.PatientAnalyticsInput
import com.sonchasapps.ilfa_analitics.domain.analytics.ServicePerformance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClinicAnalyticsCalculatorTest {
    @Test
    fun calculatesSegmentsRevenueAndLifetimeCohortsFromObservedHistory() {
        val result = ClinicAnalyticsCalculator.calculate(
            patients = listOf(
                patient(1, visits = 2, validVisits = 2, revenue = 2_000.0, recencyDays = 10, cohort = "2024-01"),
                patient(2, visits = 4, validVisits = 4, revenue = 4_000.0, recencyDays = 366, cohort = "2024-01"),
                patient(3, visits = 1, validVisits = 1, revenue = 1_000.0, recencyDays = 365, cohort = "2024-02"),
                patient(4, visits = 1, validVisits = 0, revenue = 0.0, recencyDays = 20, cohort = "2024-02"),
            ),
            months = listOf(
                ClinicMonth("2024-01", 4_000.0, 4, 4),
                ClinicMonth("2024-02", 3_000.0, 4, 3),
            ),
            services = listOf(ServicePerformance("Осмотр", 2_000.0, 2, 2, 1_000.0, 2)),
            doctors = emptyList(),
            evaluationDate = "2025-03-01",
        )

        assertEquals(7_000.0, result.totalRevenue)
        assertEquals(8L, result.visitCount)
        assertEquals(1_000.0, result.averageVisitCheck)
        assertEquals(0.5, result.repeatPatientRate)
        assertEquals(6_000.0 / 7_000.0, result.repeatRevenueShare)
        assertEquals(0.25, result.lapsedRate)
        assertEquals(1, result.segments[0].patientCount)
        assertEquals(4_000.0, result.segments[0].revenue)
        assertEquals(2, result.segments[1].patientCount)
        assertEquals(1, result.segments[2].patientCount)
        assertEquals(2, result.cohorts.size)
        assertEquals(3_000.0, result.cohorts[0].averageRealizedLtv)
        assertFalse(result.seasonalityAvailable)
        assertTrue(result.missingSources.any { it.contains("CAC") })
    }

    @Test
    fun emptyDatasetAndMissingAmountRemainUnknownRatherThanInvented() {
        val empty = ClinicAnalyticsCalculator.calculate(
            emptyList(), emptyList(), emptyList(), emptyList(), "2025-03-01",
        )
        assertEquals(0.0, empty.totalRevenue)
        assertEquals(0L, empty.visitCount)
        assertNull(empty.averageVisitCheck)
        assertNull(empty.repeatPatientRate)
        assertNull(empty.lapsedRate)
        assertFalse(empty.seasonalityAvailable)
        assertTrue(empty.segments.all { it.patientCount == 0 })

        val missingAmounts = ClinicAnalyticsCalculator.calculate(
            patients = listOf(patient(5, 1, 0, 0.0, 500, "2024-01")),
            months = listOf(ClinicMonth("2024-01", 0.0, 1, 0)),
            services = emptyList(),
            doctors = emptyList(),
            evaluationDate = "2025-03-01",
        )
        assertFalse(missingAmounts.financialDataAvailable)
        assertNull(missingAmounts.segments[1].averageVisitCheck)
        assertNull(missingAmounts.segments[1].averageRealizedLtv)
        assertFalse(missingAmounts.segments[1].financialDataAvailable)
        assertNull(missingAmounts.cohorts.single().averageRealizedLtv)
    }

    private fun patient(
        id: Long,
        visits: Int,
        validVisits: Int,
        revenue: Double,
        recencyDays: Long,
        cohort: String,
    ) = PatientAnalyticsInput(id, visits, validVisits, revenue, recencyDays, cohort)
}
