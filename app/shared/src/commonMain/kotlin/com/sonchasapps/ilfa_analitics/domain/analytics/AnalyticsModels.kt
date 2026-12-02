package com.sonchasapps.ilfa_analitics.domain.analytics

import com.ilfa.data.database.analytics.AverageCheck
import com.ilfa.data.database.analytics.Cost
import com.ilfa.data.database.analytics.RepeatRate
import com.ilfa.data.database.analytics.Revenue

enum class AnalyticsPeriod(val label: String, val monthsBack: Int?) {
    ALL("Всё время", null),
    YEAR("Год", 12),
    QUARTER("Квартал", 3),
    MONTH("Месяц", 1),
}

enum class PatientCategoryFilter(val label: String) {
    ALL("Все"),
    REGULAR("Постоянные"),
    ONE_VISIT("Один визит"),
    LAPSED("Неактивные 365+"),
    INCOMPLETE("Незавершённые"),
}

data class ServiceSummary(
    val id: Long,
    val name: String,
    val category: String?,
)

data class AnalyticsSnapshot(
    val service: ServiceSummary?,
    val serviceCount: Int,
    val totalQuantity: Long = 0L,
    val averageMonthlyQuantity: Double? = null,
    val repeatRate: RepeatRate?,
    val averageCheck: AverageCheck?,
    val revenue: Revenue?,
    val cost: Cost?,
    val profit: Double?,
    val monthlyRevenue: List<MonthlyPoint>,
    val monthlyVolume: List<MonthlyPoint>,
    val distribution: List<SegmentSlice>,
    val periodLabel: String = "Всё время",
)

data class MonthlyPoint(val month: String, val value: Double)
data class SegmentSlice(val label: String, val value: Double)
