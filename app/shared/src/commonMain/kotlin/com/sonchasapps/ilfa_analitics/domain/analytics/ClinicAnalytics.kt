package com.sonchasapps.ilfa_analitics.domain.analytics

data class PatientAnalyticsInput(
    val patientId: Long,
    val visitCount: Int,
    val validAmountVisitCount: Int,
    val realizedRevenue: Double,
    val recencyDays: Long,
    val firstVisitMonth: String,
    val potentiallyIncompleteTreatment: Boolean = false,
)

data class ClinicSegment(
    val name: String,
    val patientCount: Int,
    val patientsWithRevenue: Int,
    val revenue: Double,
    val revenueShare: Double?,
    val averageVisitCheck: Double?,
    val averageVisitFrequency: Double?,
    val averageRecencyDays: Double?,
    val averageRealizedLtv: Double?,
    val financialDataAvailable: Boolean,
    val limitation: String,
)

data class RfmTierSummary(
    val name: String,
    val description: String,
    val patientCount: Int,
    val share: Double?,
    val revenue: Double,
    val averageRecencyDays: Double?,
    val averageFrequency: Double?,
    val averageMonetary: Double?,
)

data class SeasonalityMonth(
    val monthNumber: Int,
    val label: String,
    val averageRevenue: Double,
    val averageVisits: Double,
    val seasonalityIndex: Double,
)

data class ClinicCohort(
    val month: String,
    val patientCount: Int,
    val patientsWithRevenue: Int,
    val realizedRevenue: Double?,
    val averageRealizedLtv: Double?,
    val financialDataAvailable: Boolean,
)

data class ServicePerformance(
    val name: String,
    val revenue: Double,
    val quantity: Long,
    val visits: Long,
    val averageUnitPrice: Double?,
    val validAmountLineCount: Long,
    val directCost: Double? = null,
)

data class ClinicMonth(
    val month: String,
    val revenue: Double,
    val visits: Long,
    val validAmountVisitCount: Long,
)

data class ClinicDoctorPerformance(
    val doctor: String,
    val revenue: Double,
    val visits: Long,
    val averageCheck: Double?,
    val validAmountVisitCount: Long,
)

data class ClinicAnalytics(
    val evaluationDate: String,
    val observationStart: String?,
    val observationEnd: String?,
    val totalRevenue: Double,
    val financialDataAvailable: Boolean,
    val visitCount: Long,
    val patientsWithVisits: Int,
    val averageVisitCheck: Double?,
    val averageRealizedLtv: Double?,
    val repeatPatientRate: Double?,
    val repeatRevenueShare: Double?,
    val lapsedRate: Double?,
    val months: List<ClinicMonth>,
    val services: List<ServicePerformance>,
    val doctors: List<ClinicDoctorPerformance>,
    val segments: List<ClinicSegment>,
    val rfmTiers: List<RfmTierSummary>,
    val cohorts: List<ClinicCohort>,
    val seasonalityAvailable: Boolean,
    val seasonalityMonths: List<SeasonalityMonth>,
    val missingSources: List<String>,
)

object ClinicAnalyticsCalculator {
    const val RULE_VERSION = "clinic-segments-v2"
    const val LAPSED_AFTER_DAYS = 365L
    const val INCOMPLETE_MIN_DAYS = 30L
    const val MIN_SEASONAL_MONTHS = 12

    private val prepOrSurgicalKeywords = listOf(
        "имплант", "удален", "временн", "первичн", "консультац",
        "снимок", "рентген", "кт", "ортопантомог", "слепок", "депульп",
    )
    private val completionKeywords = listOf(
        "коронк", "протез", "пломб", "реставрац", "гигиен", "чистк", "фиксац",
    )

    fun isPotentiallyIncompleteTreatment(
        latestVisitServices: List<String>,
        daysSinceLatestVisit: Long,
    ): Boolean {
        if (daysSinceLatestVisit < INCOMPLETE_MIN_DAYS || latestVisitServices.isEmpty()) return false
        val normalized = latestVisitServices.map { it.lowercase() }
        val hasPrepOrSurgery = normalized.any { label -> prepOrSurgicalKeywords.any { label.contains(it) } }
        val hasCompletionInSameVisit = normalized.any { label -> completionKeywords.any { label.contains(it) } }
        return hasPrepOrSurgery && !hasCompletionInSameVisit
    }

    fun calculate(
        patients: List<PatientAnalyticsInput>,
        months: List<ClinicMonth>,
        services: List<ServicePerformance>,
        doctors: List<ClinicDoctorPerformance>,
        evaluationDate: String,
    ): ClinicAnalytics {
        val validPatients = patients.filter { it.visitCount > 0 }
        val revenue = validPatients.sumOf { it.realizedRevenue }
        val visits = validPatients.sumOf { it.visitCount.toLong() }
        val validAmountVisits = validPatients.sumOf { it.validAmountVisitCount.toLong() }
        val patientsWithValidRevenue = validPatients.count { it.validAmountVisitCount > 0 }
        val repeatPatients = validPatients.filter { it.visitCount > 1 }
        val repeatRevenue = repeatPatients.sumOf { it.realizedRevenue }
        val repeatPatientsWithRevenue = repeatPatients.filter { it.validAmountVisitCount > 0 }
        val highValueThreshold = repeatPatientsWithRevenue
            .map { it.realizedRevenue }
            .sorted()
            .takeIf { it.isNotEmpty() }
            ?.let { it[((it.size * 3 + 3) / 4 - 1).coerceIn(0, it.lastIndex)] }

        val segments = listOf(
            segment(
                name = "Высокая ценность и регулярные",
                rows = repeatPatientsWithRevenue.filter {
                    it.realizedRevenue >= (highValueThreshold ?: Double.POSITIVE_INFINITY)
                },
                allRevenue = revenue,
                limitation = "Верхний квартиль выручки среди пациентов с 2+ визитами; относительный порог.",
            ),
            segment(
                name = "Один визит",
                rows = validPatients.filter { it.visitCount == 1 },
                allRevenue = revenue,
                limitation = "Один импортированный визит; будущие записи в источнике отсутствуют.",
            ),
            segment(
                name = "Неактивные 365+ дней",
                rows = validPatients.filter { it.recencyDays > LAPSED_AFTER_DAYS },
                allRevenue = revenue,
                limitation = "Порог 365 дней; отсутствие визита может отражать неполноту архива.",
            ),
            segment(
                name = "Незавершённое лечение (эвристика)",
                rows = validPatients.filter { it.potentiallyIncompleteTreatment },
                allRevenue = revenue,
                limitation = "Правило по услугам последнего визита (≥30 дн. без последующего завершения); требует проверки по медплану.",
            ),
        )

        val rfmTiers = buildRfmTiers(validPatients, highValueThreshold)

        val cohorts = validPatients.groupBy { it.firstVisitMonth }
            .toSortedMap()
            .map { (month, cohort) ->
                val cohortRevenue = cohort.sumOf { it.realizedRevenue }
                val patientsWithRevenue = cohort.count { it.validAmountVisitCount > 0 }
                val financialDataAvailable = patientsWithRevenue > 0
                ClinicCohort(
                    month = month,
                    patientCount = cohort.size,
                    patientsWithRevenue = patientsWithRevenue,
                    realizedRevenue = cohortRevenue.takeIf { financialDataAvailable },
                    averageRealizedLtv = (cohortRevenue / patientsWithRevenue).takeIf { financialDataAvailable },
                    financialDataAvailable = financialDataAvailable,
                )
            }

        val seasonalityAvailable = months.size >= MIN_SEASONAL_MONTHS
        val seasonalityMonths = if (seasonalityAvailable) calculateSeasonality(months) else emptyList()

        return ClinicAnalytics(
            evaluationDate = evaluationDate,
            observationStart = months.firstOrNull()?.month,
            observationEnd = months.lastOrNull()?.month,
            totalRevenue = revenue,
            financialDataAvailable = validAmountVisits > 0,
            visitCount = visits,
            patientsWithVisits = validPatients.size,
            averageVisitCheck = revenue.takeIf { validAmountVisits > 0 }?.div(validAmountVisits),
            averageRealizedLtv = revenue.takeIf { patientsWithValidRevenue > 0 }?.div(patientsWithValidRevenue),
            repeatPatientRate = repeatPatients.size.toDouble().takeIf { validPatients.isNotEmpty() }
                ?.div(validPatients.size),
            repeatRevenueShare = repeatRevenue.takeIf { revenue > 0 }?.div(revenue),
            lapsedRate = segments[2].patientCount.toDouble().takeIf { validPatients.isNotEmpty() }
                ?.div(validPatients.size),
            months = months,
            services = services,
            doctors = doctors,
            segments = segments,
            rfmTiers = rfmTiers,
            cohorts = cohorts,
            seasonalityAvailable = seasonalityAvailable,
            seasonalityMonths = seasonalityMonths,
            missingSources = listOf(
                "Каналы привлечения и CAC",
                "Медицинские планы лечения",
                "Себестоимость услуг",
                "Записи на будущие визиты",
                "Согласия, отказы и результаты коммуникаций",
            ),
        )
    }

    private fun buildRfmTiers(
        patients: List<PatientAnalyticsInput>,
        highValueThreshold: Double?,
    ): List<RfmTierSummary> {
        val total = patients.size
        val vip = patients.filter {
            it.visitCount >= 2 && it.recencyDays <= 180 &&
                it.realizedRevenue >= (highValueThreshold ?: Double.POSITIVE_INFINITY)
        }
        val vipIds = vip.map { it.patientId }.toSet()
        val loyal = patients.filter {
            it.patientId !in vipIds && it.visitCount >= 2 && it.recencyDays <= LAPSED_AFTER_DAYS
        }
        val loyalIds = loyal.map { it.patientId }.toSet()
        val atRisk = patients.filter {
            it.patientId !in vipIds && it.patientId !in loyalIds && it.recencyDays > LAPSED_AFTER_DAYS
        }
        val atRiskIds = atRisk.map { it.patientId }.toSet()
        val recentSingle = patients.filter {
            it.patientId !in vipIds && it.patientId !in loyalIds && it.patientId !in atRiskIds
        }
        return listOf(
            rfmTier("VIP / Ядро", "2+ визита, ≤180 дн., верхний квартиль LTV", vip, total),
            rfmTier("Лояльные", "2+ визита, визит за последние 365 дн.", loyal, total),
            rfmTier("Требуют возврата", "Последний визит более 365 дн. назад", atRisk, total),
            rfmTier("Новые / Разовые", "1 визит за последний год", recentSingle, total),
        )
    }

    private fun rfmTier(
        name: String,
        description: String,
        rows: List<PatientAnalyticsInput>,
        totalPatients: Int,
    ): RfmTierSummary {
        val revenue = rows.sumOf { it.realizedRevenue }
        val withRevenue = rows.filter { it.validAmountVisitCount > 0 }
        return RfmTierSummary(
            name = name,
            description = description,
            patientCount = rows.size,
            share = if (totalPatients > 0) rows.size.toDouble() / totalPatients else null,
            revenue = revenue,
            averageRecencyDays = rows.map { it.recencyDays.toDouble() }.average().takeIf { rows.isNotEmpty() },
            averageFrequency = rows.map { it.visitCount.toDouble() }.average().takeIf { rows.isNotEmpty() },
            averageMonetary = if (withRevenue.isNotEmpty()) revenue / withRevenue.size else null,
        )
    }

    private fun calculateSeasonality(months: List<ClinicMonth>): List<SeasonalityMonth> {
        val monthLabels = listOf(
            "Янв", "Фев", "Мар", "Апр", "Май", "Июн",
            "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек",
        )
        val byMonthNum = months.mapNotNull { cm ->
            val num = cm.month.substringAfter('-', "").toIntOrNull()?.takeIf { it in 1..12 } ?: return@mapNotNull null
            num to cm
        }.groupBy({ it.first }, { it.second })

        val avgList = (1..12).mapNotNull { m ->
            val items = byMonthNum[m].orEmpty()
            if (items.isEmpty()) null
            else Triple(
                m,
                items.map { it.revenue }.average(),
                items.map { it.visits.toDouble() }.average(),
            )
        }
        val overallAvg = avgList.map { it.second }.average().takeIf { it > 0 } ?: 1.0
        return avgList.map { (m, avgRev, avgVisits) ->
            SeasonalityMonth(
                monthNumber = m,
                label = monthLabels[m - 1],
                averageRevenue = avgRev,
                averageVisits = avgVisits,
                seasonalityIndex = avgRev / overallAvg,
            )
        }
    }

    private fun segment(
        name: String,
        rows: List<PatientAnalyticsInput>,
        allRevenue: Double,
        limitation: String,
    ): ClinicSegment {
        val revenue = rows.sumOf { it.realizedRevenue }
        val validVisits = rows.sumOf { it.validAmountVisitCount }
        val patientsWithRevenue = rows.count { it.validAmountVisitCount > 0 }
        return ClinicSegment(
            name = name,
            patientCount = rows.size,
            patientsWithRevenue = patientsWithRevenue,
            revenue = revenue,
            revenueShare = revenue.takeIf { allRevenue > 0 }?.div(allRevenue),
            averageVisitCheck = revenue.takeIf { validVisits > 0 }?.div(validVisits),
            averageVisitFrequency = rows.map { it.visitCount.toDouble() }.average().takeIf { rows.isNotEmpty() },
            averageRecencyDays = rows.map { it.recencyDays.toDouble() }.average().takeIf { rows.isNotEmpty() },
            averageRealizedLtv = revenue.takeIf { validVisits > 0 }?.div(patientsWithRevenue),
            financialDataAvailable = validVisits > 0,
            limitation = limitation,
        )
    }
}
