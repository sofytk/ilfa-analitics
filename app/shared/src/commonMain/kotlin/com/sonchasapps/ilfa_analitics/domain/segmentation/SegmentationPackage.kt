package com.sonchasapps.ilfa_analitics.domain.segmentation

import com.sonchasapps.ilfa_analitics.domain.model.PatientSegment

data class RfmMetrics(
    val recencyDays: Int,
    val frequency: Int,
    val monetaryMinor: Long,
)

object SegmentationRules {
    const val RULE_VERSION = "lapsed-v1"

    fun rfmSegment(metrics: RfmMetrics, lapsedDays: Int = 365): String = when {
        metrics.frequency == 1 -> "one-time"
        metrics.recencyDays > lapsedDays -> "lapsed"
        metrics.monetaryMinor >= 100_000_00L -> "high-value"
        else -> "regular"
    }

    fun assign(
        patientId: Long,
        metrics: RfmMetrics,
        evaluationEpochMs: Long,
        lapsedDays: Int = 365,
    ): PatientSegment {
        val segment = rfmSegment(metrics, lapsedDays)
        val reason = when (segment) {
            "one-time" -> "one_distinct_visit"
            "lapsed" -> "no_visit_more_than_${lapsedDays}_days"
            "high-value" -> "historical_revenue_threshold"
            else -> "multiple_visits_within_active_threshold"
        }
        return PatientSegment(
            patientId = patientId,
            segment = segment,
            ruleVersion = RULE_VERSION,
            evaluationEpochMs = evaluationEpochMs,
            reasonCodes = listOf(reason),
            supportingMetrics = mapOf(
                "recencyDays" to metrics.recencyDays.toString(),
                "frequency" to metrics.frequency.toString(),
                "monetaryMinor" to metrics.monetaryMinor.toString(),
            ),
            limitation = "Настройки порогов и сегментация требуют подтверждения клиники.",
        )
    }
}

object AnalyticsFormulas {
    fun averageVisitCheck(revenueMinor: Long, distinctVisitCount: Int): Long? =
        if (distinctVisitCount > 0) revenueMinor / distinctVisitCount else null

    fun averageServicePrice(serviceRevenueMinor: Long, serviceQuantity: Int): Long? =
        if (serviceQuantity > 0) serviceRevenueMinor / serviceQuantity else null

    fun repeatRate(patientVisitCounts: Map<Long, Int>): Double? {
        if (patientVisitCounts.isEmpty()) return null
        val repeat = patientVisitCounts.values.count { it >= 2 }
        return repeat.toDouble() / patientVisitCounts.size
    }

    fun realizedLtv(revenueMinor: Long): Long = revenueMinor
}

