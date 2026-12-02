package com.sonchasapps.ilfa_analitics.data.repository

import com.ilfa.data.database.analytics.AverageCheck
import com.ilfa.data.database.analytics.RepeatRate
import com.ilfa.data.database.analytics.Revenue
import com.sonchasapps.ilfa_analitics.data.database.IlfaDatabase
import com.sonchasapps.ilfa_analitics.domain.analytics.*
import com.sonchasapps.ilfa_analitics.domain.model.IsoDateUtil
import com.sonchasapps.ilfa_analitics.domain.repository.AnalyticsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SqlDelightAnalyticsRepositoryImpl(
    private val db: IlfaDatabase,
    @Suppress("unused") private val scope: CoroutineScope,
) : AnalyticsRepository {

    override suspend fun services(): List<ServiceSummary> = withContext(Dispatchers.IO) {
        db.serviceQueries.selectAllServices().executeAsList().map { row ->
            ServiceSummary(id = row.id, name = row.name, category = row.category)
        }
    }

    override suspend fun snapshot(serviceId: Long, period: AnalyticsPeriod): AnalyticsSnapshot =
        withContext(Dispatchers.IO) {
            val service = db.serviceQueries.selectById(serviceId).executeAsOneOrNull()
                ?: return@withContext AnalyticsSnapshot(
                    service = null,
                    serviceCount = 0,
                    repeatRate = null,
                    averageCheck = null,
                    revenue = null,
                    cost = null,
                    profit = null,
                    monthlyRevenue = emptyList(),
                    monthlyVolume = emptyList(),
                    distribution = emptyList(),
                    periodLabel = period.label,
                )

            val (startDate, endDate) = resolveDateRange(period)
            val summary = db.serviceQueries.serviceSummaryInRange(serviceId, startDate, endDate).executeAsOneOrNull()
            val repeat = db.serviceQueries.repeatRateForServiceInRange(serviceId, startDate, endDate)
                .executeAsOneOrNull()?.expr
            val monthlyRev = db.serviceQueries.monthlyRevenueInRange(serviceId, startDate, endDate)
                .executeAsList().map { MonthlyPoint(it.month, it.value_ ?: 0.0) }
            val monthlyVol = db.serviceQueries.monthlyVolumeInRange(serviceId, startDate, endDate)
                .executeAsList().map { MonthlyPoint(it.month, it.value_.toDouble()) }
            val dist = db.serviceQueries.segmentDistributionInRange(serviceId, startDate, endDate)
                .executeAsList().map { SegmentSlice(it.label, it.value_ ?: 0.0) }
            val totalQty = summary?.quantity ?: 0L
            val avgMonthlyQty = if (monthlyVol.isNotEmpty()) totalQty.toDouble() / monthlyVol.size else null

            AnalyticsSnapshot(
                service = ServiceSummary(service.id, service.name, service.category),
                serviceCount = db.serviceQueries.countServices().executeAsOne().toInt(),
                totalQuantity = totalQty,
                averageMonthlyQuantity = avgMonthlyQty,
                repeatRate = repeat?.let { RepeatRate(it) },
                averageCheck = summary?.average_check?.let { AverageCheck(it) },
                revenue = summary?.revenue?.let { Revenue(it) },
                cost = db.analyticsQueries.cost(serviceId).executeAsOneOrNull(),
                profit = null,
                monthlyRevenue = monthlyRev,
                monthlyVolume = monthlyVol,
                distribution = dist,
                periodLabel = period.label,
            )
        }

    override suspend fun clinicAnalytics(
        period: AnalyticsPeriod,
        category: PatientCategoryFilter,
    ): ClinicAnalytics = withContext(Dispatchers.IO) {
        val persistence = db.domainPersistenceQueries
        val evaluationDate = persistence.analyticsEvaluationDate().executeAsOne()
        val (startDate, endDate) = resolveDateRange(period, evaluationDate)

        val events = persistence.patientServiceEventsForAnalytics(startDate, endDate).executeAsList()
        val latestVisitServicesByPatient = mutableMapOf<Long, Pair<String, MutableList<String>>>()
        events.forEach { row ->
            val current = latestVisitServicesByPatient[row.patient_id]
            val label = row.service_label
            if (current == null || row.visit_date > current.first) {
                val list = mutableListOf<String>()
                if (!label.isNullOrBlank()) list += label
                latestVisitServicesByPatient[row.patient_id] = row.visit_date to list
            } else if (row.visit_date == current.first && !label.isNullOrBlank()) {
                current.second += label
            }
        }
        val evalDays = IsoDateUtil.daysFromEpoch(evaluationDate)

        val allPatients = persistence.clinicPatientMetricsInRange(evaluationDate, startDate, endDate)
            .executeAsList().map { row ->
                val latestServices = latestVisitServicesByPatient[row.patient_id]?.second.orEmpty()
                val recency = row.recency_days
                val daysSinceLatest = evalDays?.let { e ->
                    IsoDateUtil.daysFromEpoch(latestVisitServicesByPatient[row.patient_id]?.first)?.let { e - it }
                } ?: recency
                PatientAnalyticsInput(
                    patientId = row.patient_id,
                    visitCount = row.visit_count.toInt(),
                    validAmountVisitCount = row.valid_amount_visit_count.toInt(),
                    realizedRevenue = row.realized_revenue,
                    recencyDays = recency,
                    firstVisitMonth = row.first_visit_month,
                    potentiallyIncompleteTreatment = ClinicAnalyticsCalculator.isPotentiallyIncompleteTreatment(
                        latestServices,
                        daysSinceLatest,
                    ),
                )
            }

        if (category == PatientCategoryFilter.ALL) {
            val months = persistence.clinicRevenueByMonthInRange(startDate, endDate).executeAsList().map { row ->
                ClinicMonth(row.month, row.revenue, row.visit_count, row.valid_amount_visit_count)
            }
            val services = persistence.clinicServicePerformanceInRange(startDate, endDate).executeAsList().map { row ->
                ServicePerformance(
                    name = row.service_name,
                    revenue = row.revenue,
                    quantity = row.quantity,
                    visits = row.visit_count,
                    averageUnitPrice = row.average_unit_price,
                    validAmountLineCount = row.valid_amount_line_count,
                    directCost = null,
                )
            }
            val doctors = persistence.clinicDoctorPerformanceInRange(startDate, endDate).executeAsList().map { row ->
                ClinicDoctorPerformance(
                    doctor = row.doctor,
                    revenue = row.revenue,
                    visits = row.visit_count,
                    averageCheck = row.average_check,
                    validAmountVisitCount = row.valid_amount_visit_count,
                )
            }
            return@withContext ClinicAnalyticsCalculator.calculate(allPatients, months, services, doctors, evaluationDate)
        }

        val filteredPatients = allPatients.filter { p ->
            when (category) {
                PatientCategoryFilter.ALL -> true
                PatientCategoryFilter.REGULAR -> p.visitCount >= 2 && p.recencyDays <= ClinicAnalyticsCalculator.LAPSED_AFTER_DAYS
                PatientCategoryFilter.ONE_VISIT -> p.visitCount == 1
                PatientCategoryFilter.LAPSED -> p.recencyDays > ClinicAnalyticsCalculator.LAPSED_AFTER_DAYS
                PatientCategoryFilter.INCOMPLETE -> p.potentiallyIncompleteTreatment
            }
        }
        val allowedIds = filteredPatients.map { it.patientId }.toSet()
        if (allowedIds.isEmpty()) {
            return@withContext ClinicAnalyticsCalculator.calculate(emptyList(), emptyList(), emptyList(), emptyList(), evaluationDate)
        }

        // Compute filtered monthly, service, and doctor aggregates directly from in-range visits of matching patients.
        val filteredVisits = db.patientQueries.run {
            allowedIds.flatMap { pid ->
                visitsForPatient(pid).executeAsList()
                    .filter { it.visit_date >= startDate && it.visit_date <= endDate }
                    .map { pid to it }
            }
        }
        val months = filteredVisits
            .groupBy { (_, v) -> v.visit_date.take(7) }
            .toSortedMap()
            .map { (month, list) ->
                ClinicMonth(
                    month = month,
                    revenue = list.sumOf { it.second.amount ?: 0.0 },
                    visits = list.size.toLong(),
                    validAmountVisitCount = list.count { it.second.amount != null }.toLong(),
                )
            }
        val doctors = filteredVisits
            .groupBy { (_, v) -> v.doctor?.takeIf { it.isNotBlank() } ?: "Не указан" }
            .map { (doc, list) ->
                val validAmounts = list.mapNotNull { it.second.amount }
                ClinicDoctorPerformance(
                    doctor = doc,
                    revenue = validAmounts.sum(),
                    visits = list.size.toLong(),
                    averageCheck = if (validAmounts.isNotEmpty()) validAmounts.average() else null,
                    validAmountVisitCount = validAmounts.size.toLong(),
                )
            }
            .sortedByDescending { it.revenue }

        val serviceEvents = events.filter { it.patient_id in allowedIds && !it.service_label.isNullOrBlank() }
        val services = serviceEvents
            .groupBy { it.service_label!! }
            .map { (name, list) ->
                val distinctVisits = list.map { it.visit_id }.distinct().size.toLong()
                val visitRevMap = list.distinctBy { it.visit_id }.associate { it.visit_id to it.visit_amount }
                val totalRev = visitRevMap.values.filterNotNull().sum()
                ServicePerformance(
                    name = name,
                    revenue = totalRev,
                    quantity = list.size.toLong(),
                    visits = distinctVisits,
                    averageUnitPrice = if (list.isNotEmpty() && totalRev > 0) totalRev / list.size else null,
                    validAmountLineCount = visitRevMap.values.count { it != null }.toLong(),
                )
            }
            .sortedByDescending { it.revenue }

        ClinicAnalyticsCalculator.calculate(filteredPatients, months, services, doctors, evaluationDate)
    }

    private fun resolveDateRange(
        period: AnalyticsPeriod,
        fallbackEnd: String = "9999-12-31",
    ): Pair<String, String> {
        val monthsBack = period.monthsBack ?: return "0000-01-01" to "9999-12-31"
        val maxVisitDate = db.domainPersistenceQueries.clinicMaxVisitDate().executeAsOneOrNull()?.MAX
            ?: fallbackEnd
        val startDate = IsoDateUtil.subtractMonthsIso(maxVisitDate, monthsBack)
        return startDate to maxVisitDate
    }
}
