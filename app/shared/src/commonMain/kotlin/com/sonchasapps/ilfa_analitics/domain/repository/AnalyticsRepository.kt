package com.sonchasapps.ilfa_analitics.domain.repository

import com.sonchasapps.ilfa_analitics.domain.analytics.AnalyticsPeriod
import com.sonchasapps.ilfa_analitics.domain.analytics.AnalyticsSnapshot
import com.sonchasapps.ilfa_analitics.domain.analytics.ClinicAnalytics
import com.sonchasapps.ilfa_analitics.domain.analytics.PatientCategoryFilter
import com.sonchasapps.ilfa_analitics.domain.analytics.ServiceSummary

interface AnalyticsRepository {
    suspend fun services(): List<ServiceSummary>
    suspend fun snapshot(serviceId: Long, period: AnalyticsPeriod = AnalyticsPeriod.ALL): AnalyticsSnapshot
    suspend fun clinicAnalytics(
        period: AnalyticsPeriod = AnalyticsPeriod.ALL,
        category: PatientCategoryFilter = PatientCategoryFilter.ALL,
    ): ClinicAnalytics
}
