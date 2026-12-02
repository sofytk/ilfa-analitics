package com.sonchasapps.ilfa_analitics.data.repository

import com.sonchasapps.ilfa_analitics.data.database.IlfaDatabase
import com.sonchasapps.ilfa_analitics.domain.analytics.ClinicAnalyticsCalculator
import com.sonchasapps.ilfa_analitics.domain.customers.PatientProfile
import com.sonchasapps.ilfa_analitics.domain.customers.PatientSummary
import com.sonchasapps.ilfa_analitics.domain.customers.VisitRecord
import com.sonchasapps.ilfa_analitics.domain.model.IsoDateUtil
import com.sonchasapps.ilfa_analitics.domain.repository.CustomersRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SqlDelightCustomersRepositoryImpl(
    private val db: IlfaDatabase,
    @Suppress("unused") private val scope: CoroutineScope,
) : CustomersRepository {

    override suspend fun patients(): List<PatientSummary> = withContext(Dispatchers.IO) {
        val evaluationDate = db.domainPersistenceQueries.analyticsEvaluationDate().executeAsOne()
        val evalDays = IsoDateUtil.daysFromEpoch(evaluationDate)
        val eventsByPatient = db.domainPersistenceQueries.allPatientServiceEvents()
            .executeAsList()
            .groupBy { it.patient_id }

        db.patientQueries.selectAllPatients().executeAsList().map { row ->
            val patientEvents = eventsByPatient[row.id].orEmpty()
            val visitsGrouped = patientEvents.groupBy { it.visit_id }
            val visitCount = visitsGrouped.size
            val latestDate = visitsGrouped.values.maxOfOrNull { it.first().visit_date }
            val latestServices = if (latestDate != null) {
                visitsGrouped.values
                    .filter { it.first().visit_date == latestDate }
                    .flatMap { list -> list.mapNotNull { it.service_label } }
            } else emptyList()
            val daysSinceLatest = if (evalDays != null && latestDate != null) {
                IsoDateUtil.daysFromEpoch(latestDate)?.let { evalDays - it }
            } else null

            val incomplete = if (latestDate != null && daysSinceLatest != null) {
                ClinicAnalyticsCalculator.isPotentiallyIncompleteTreatment(latestServices, daysSinceLatest)
            } else false

            val segment = row.segment?.takeIf { it.isNotBlank() } ?: when {
                visitCount == 0 -> "Без визитов"
                incomplete -> "Незавершённое лечение"
                daysSinceLatest != null && daysSinceLatest > ClinicAnalyticsCalculator.LAPSED_AFTER_DAYS -> "Неактивен 365+ дн."
                visitCount >= 2 -> "Постоянный клиент"
                else -> "Один визит"
            }

            PatientSummary(
                id = row.id,
                fullName = buildString {
                    append(row.surname)
                    append(' ')
                    append(row.name)
                    row.patronymic?.takeIf { it.isNotBlank() }?.let {
                        append(' ')
                        append(it)
                    }
                },
                initials = buildString {
                    row.surname.firstOrNull()?.let { append(it) }
                    row.name.firstOrNull()?.let { append(it) }
                }.uppercase(),
                segment = segment,
            )
        }
    }

    override suspend fun profile(id: Long): PatientProfile = withContext(Dispatchers.IO) {
        val p = db.patientQueries.selectPatientById(id).executeAsOne()
        val evaluationDate = db.domainPersistenceQueries.analyticsEvaluationDate().executeAsOne()

        val visits = db.patientQueries.visitsForPatient(id).executeAsList().map { v ->
            VisitRecord(
                dateIso = v.visit_date,
                time = v.visit_time,
                doctor = v.doctor,
                services = db.patientQueries.servicesForVisit(v.id).executeAsList(),
                amount = v.amount,
            )
        }

        val visitDays = visits.mapNotNull { IsoDateUtil.daysFromEpoch(it.dateIso) }.sorted()
        val averageIntervalDays = if (visitDays.size >= 2) {
            (visitDays.last() - visitDays.first()).toDouble() / (visitDays.size - 1)
        } else null

        val evalDays = IsoDateUtil.daysFromEpoch(evaluationDate)
        val latestVisit = visits.firstOrNull()
        val daysSinceLatest = if (evalDays != null && latestVisit != null) {
            IsoDateUtil.daysFromEpoch(latestVisit.dateIso)?.let { evalDays - it }
        } else null

        val allServiceNames = visits.flatMap { it.services }.map { it.lowercase() }
        val incomplete = if (latestVisit != null && daysSinceLatest != null) {
            ClinicAnalyticsCalculator.isPotentiallyIncompleteTreatment(latestVisit.services, daysSinceLatest)
        } else false

        val computedSegment = p.segment?.takeIf { it.isNotBlank() } ?: when {
            visits.isEmpty() -> "Без визитов"
            incomplete -> "Незавершённое лечение"
            daysSinceLatest != null && daysSinceLatest > ClinicAnalyticsCalculator.LAPSED_AFTER_DAYS -> "Неактивен 365+ дн."
            visits.size >= 2 -> "Постоянный клиент"
            else -> "Один визит"
        }

        val (recommendation, strategyKey) = buildRecommendation(
            visitCount = visits.size,
            allServiceNames = allServiceNames,
            incomplete = incomplete,
            daysSinceLatest = daysSinceLatest,
        )

        PatientProfile(
            id = p.id,
            surname = p.surname,
            name = p.name,
            patronymic = p.patronymic,
            dateOfBirth = p.date_of_birth,
            gender = p.gender,
            phone = p.phone,
            phoneVisible = p.phone_visible,
            historicalRevenue = db.patientQueries.historicalRevenue(id).executeAsOneOrNull(),
            visitCount = visits.size,
            lastVisitIso = db.patientQueries.lastVisit(id).executeAsOneOrNull(),
            frequentService = db.patientQueries.frequentService(id).executeAsOneOrNull(),
            segment = computedSegment,
            visits = visits,
            ageYears = IsoDateUtil.ageYears(p.date_of_birth, evaluationDate),
            averageIntervalDays = averageIntervalDays,
            personalRecommendation = recommendation,
            recommendedStrategyKey = strategyKey,
        )
    }

    private fun buildRecommendation(
        visitCount: Int,
        allServiceNames: List<String>,
        incomplete: Boolean,
        daysSinceLatest: Long?,
    ): Pair<String, String> = when {
        allServiceNames.any { it.contains("имплант") } ->
            "В истории есть имплантация. Рекомендуем плановый профилактический осмотр и гигиену." to "implants_12m"
        incomplete ->
            "Последний визит включал подготовительный или хирургический этап. Стоит пригласить на проверку завершения лечения." to "incomplete_treatment"
        visitCount == 1 ->
            "Пациент был в клинике один раз. Уместно бережное приглашение на профилактический осмотр и диагностику кариеса." to "one_visit_return"
        daysSinceLatest != null && daysSinceLatest >= 180 ->
            "Прошло более 6 месяцев с последнего визита. Рекомендуем профилактический осмотр и профессиональную гигиену." to "caries_6m"
        else ->
            "Пациент посещает клинику регулярно. Рекомендуем поддерживать график профилактических осмотров." to "regular_care"
    }
}
