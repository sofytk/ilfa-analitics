package com.sonchasapps.ilfa_analitics.data.repository

import com.sonchasapps.ilfa_analitics.data.database.IlfaDatabase
import com.sonchasapps.ilfa_analitics.domain.analytics.ClinicAnalyticsCalculator
import com.sonchasapps.ilfa_analitics.domain.analytics.MonthlyPoint
import com.sonchasapps.ilfa_analitics.domain.marketing.*
import com.sonchasapps.ilfa_analitics.domain.model.IsoDateUtil
import com.sonchasapps.ilfa_analitics.domain.repository.MarketingRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class SqlDelightMarketingRepositoryImpl(
    private val db: IlfaDatabase,
    @Suppress("unused") private val scope: CoroutineScope,
) : MarketingRepository {

    private data class PatientEventAggregate(
        val patientId: Long,
        val fullName: String,
        val phone: String?,
        val phoneVisible: Long,
        val ageYears: Int?,
        val visitCount: Int,
        val totalRevenue: Double,
        val recencyDays: Long,
        val allServicesLower: Set<String>,
        val latestVisitServices: List<String>,
        val potentiallyIncomplete: Boolean,
    )

    private data class PresetSeed(
        val key: String,
        val title: String,
        val subtitle: String,
        val rationale: String,
        val eligibilityRule: String,
        val baselineRate: Double,
        val scenarioRate: Double,
        val assumptions: List<String>,
        val exclusions: List<String>,
        val message: String,
        val keyword: String?,
        val minVisits: Int,
        val minRecencyDays: Int,
    )

    private val defaultPresets = listOf(
        PresetSeed(
            key = "implants_12m",
            title = "Пациенты с имплантами",
            subtitle = "Напоминание о профилактике через 12 месяцев",
            rationale = "Контрольный осмотр и профессиональная гигиена после имплантации поддерживают стабильность результата и долгосрочную приверженность.",
            eligibilityRule = "Услуги содержат «имплант» и последний визит ≥ 180 дней назад (или все пациенты с имплантацией при короткой истории).",
            baselineRate = 0.14,
            scenarioRate = 0.28,
            assumptions = listOf(
                "Базовая вероятность самостоятельного возврата без напоминания: 14% (сценарная оценка)",
                "Ожидаемый отклик на персональное напоминание: 28% (до накопления истории кампаний)",
                "Доп. выручка рассчитана от среднего чека по реальным визитам в локальной БД",
            ),
            exclusions = listOf(
                "Пациенты с визитом за последние 60 дней",
                "Пациенты без контактного телефона для прямой связи",
                "Пациенты, отказавшиеся от коммуникаций (требует сверки в МИС)",
            ),
            message = "Здравствуйте! Рекомендуем пройти плановый профилактический осмотр и профессиональную гигиену после имплантации. Это поможет сохранить результат надолго.",
            keyword = "имплант",
            minVisits = 1,
            minRecencyDays = 180,
        ),
        PresetSeed(
            key = "caries_6m",
            title = "Профилактика кариеса",
            subtitle = "Предложение проверки через 6 месяцев",
            rationale = "Пациенты после гигиены или лечения кариеса без визита более 6 месяцев хорошо откликаются на бережное профилактическое приглашение.",
            eligibilityRule = "В истории есть гигиена/чистка/кариес/пломбирование, последний визит ≥ 180 дней назад.",
            baselineRate = 0.12,
            scenarioRate = 0.24,
            assumptions = listOf(
                "Сценарная оценка конверсии: 24% против базовых 12%",
                "Горизонт оценки эффекта: 3 месяца после запуска",
            ),
            exclusions = listOf(
                "Пациенты, посещавшие клинику менее 180 дней назад",
                "Без подтверждённого согласия на рассылку",
            ),
            message = "Здравствуйте! Прошло около 6 месяцев с вашего прошлого визита. Будем рады пригласить вас на профилактический осмотр и бережную диагностику.",
            keyword = "гигиен",
            minVisits = 1,
            minRecencyDays = 180,
        ),
        PresetSeed(
            key = "regular_care",
            title = "Забота о постоянных клиентах",
            subtitle = "Персональные предложения по истории визитов",
            rationale = "Повторные пациенты формируют основную устойчивую выручку клиники; регулярное сервисное сопровождение удерживает лояльность.",
            eligibilityRule = "Не менее 2 импортированных визитов в истории клиники.",
            baselineRate = 0.22,
            scenarioRate = 0.34,
            assumptions = listOf(
                "Базовый органический возврат лояльных пациентов: 22%",
                "Сценарный отклик при персональном сервисе: 34%",
            ),
            exclusions = listOf(
                "Пациенты с разовым визитом",
                "Требует проверки актуальной записи в расписании",
            ),
            message = "Здравствуйте! Благодарим за доверие нашей клинике. Подготовили для вас удобное время для планового профилактического осмотра.",
            keyword = null,
            minVisits = 2,
            minRecencyDays = 0,
        ),
        PresetSeed(
            key = "one_visit_return",
            title = "Возврат после одного визита",
            subtitle = "Мягкое приглашение на повторный осмотр",
            rationale = "Пациенты с одним визитом > 90 дней назад — основной резерв повторных обращений и роста LTV.",
            eligibilityRule = "Ровно 1 визит в базе и последний визит ≥ 90 дней назад.",
            baselineRate = 0.06,
            scenarioRate = 0.16,
            assumptions = listOf(
                "Консервативная базовая доля возврата: 6%",
                "Сценарный возврат после заботливого напоминания: 16%",
            ),
            exclusions = listOf(
                "Пациенты с 2 и более визитами",
                "Визиты за последние 90 дней",
            ),
            message = "Здравствуйте! Надеемся, что визит в нашу клинику оставил приятные впечатления. Приглашаем на профилактический осмотр в удобное для вас время.",
            keyword = null,
            minVisits = 1,
            minRecencyDays = 90,
        ),
        PresetSeed(
            key = "incomplete_treatment",
            title = "Незавершённое лечение",
            subtitle = "Приглашение на продолжение этапа лечения",
            rationale = "Выявляет пациентов, у которых последний визит включал диагностический или подготовительный этап без последующего завершения.",
            eligibilityRule = "Подготовительная/хирургическая услуга в последнем визите ≥ 30 дней назад без последующей реставрации/коронки.",
            baselineRate = 0.10,
            scenarioRate = 0.26,
            assumptions = listOf(
                "Основано на эвристике последовательности услуг",
                "Перед контактом требуется сверка с медицинским планом лечения",
            ),
            exclusions = listOf(
                "Пациенты с визитом за последние 30 дней",
                "Обязательная проверка врачом перед отправкой",
            ),
            message = "Здравствуйте! Напоминаем о важности своевременного продолжения планового лечения. Администратор поможет подобрать комфортное время визита.",
            keyword = null,
            minVisits = 1,
            minRecencyDays = 30,
        ),
        PresetSeed(
            key = "senior_care",
            title = "Для старшего поколения",
            subtitle = "Надёжность, комфорт и гарантии",
            rationale = "Деликатная коммуникация для пациентов 60+ с акцентом на бережный приём, комфорт и понятные гарантии.",
            eligibilityRule = "Указана дата рождения, возраст ≥ 60 лет на дату оценки.",
            baselineRate = 0.11,
            scenarioRate = 0.21,
            assumptions = listOf(
                "Отбор только при наличии достоверной даты рождения в источнике",
                "Без даты рождения аудитория отображается как 0",
            ),
            exclusions = listOf(
                "Пациенты без указанной даты рождения",
                "Не допускается возрастная дискриминация в тексте",
            ),
            message = "Здравствуйте! Мы уделяем особое внимание комфорту и надёжности лечения. Будем рады помочь с плановым осмотром в удобное для вас время.",
            keyword = null,
            minVisits = 1,
            minRecencyDays = 0,
        ),
    )

    override suspend fun strategies(): List<StrategySummary> = withContext(Dispatchers.IO) {
        ensureDefaultStrategiesSeeded()
        val aggregates = loadPatientAggregates()
        db.marketingQueries.selectAllStrategies().executeAsList().map { row ->
            val matched = matchAudience(
                aggregates = aggregates,
                strategyKey = row.strategy_key,
                keyword = row.service_keyword,
                minVisits = row.min_visits.toInt(),
                minRecencyDays = row.min_recency_days.toInt(),
            )
            StrategySummary(
                id = row.id,
                strategyKey = row.strategy_key,
                title = row.title,
                subtitle = row.subtitle.ifBlank { row.strategy_key.orEmpty() },
                audienceSize = matched.size,
                isCustom = row.is_custom != 0L,
                iconKind = iconForKey(row.strategy_key, row.is_custom != 0L),
            )
        }
    }

    override suspend fun detail(id: Long): StrategyDetail = withContext(Dispatchers.IO) {
        ensureDefaultStrategiesSeeded()
        val row = db.marketingQueries.selectStrategyById(id).executeAsOne()
        val approved = db.marketingQueries.isApproved(id).executeAsOne() > 0L
        val aggregates = loadPatientAggregates()
        val matched = matchAudience(
            aggregates = aggregates,
            strategyKey = row.strategy_key,
            keyword = row.service_keyword,
            minVisits = row.min_visits.toInt(),
            minRecencyDays = row.min_recency_days.toInt(),
        )

        val clinicAvgCheck = aggregates.filter { it.totalRevenue > 0 && it.visitCount > 0 }
            .let { list ->
                val visits = list.sumOf { it.visitCount }
                if (visits > 0) list.sumOf { it.totalRevenue } / visits else 4_500.0
            }

        val baselineRate = row.baseline_rate ?: 0.10
        val scenarioRate = row.scenario_rate ?: 0.22
        val audienceCount = matched.size
        val incrementalConversions = (audienceCount * (scenarioRate - baselineRate)).coerceAtLeast(0.0)
        val extraRevenue = if (audienceCount > 0) incrementalConversions * clinicAvgCheck else null

        val projectionMonths = listOf("Мес. 1", "Мес. 2", "Мес. 3")
        val weights = listOf(0.45, 0.80, 1.0)
        val baseTotalRev = audienceCount * baselineRate * clinicAvgCheck
        val scenTotalRev = audienceCount * scenarioRate * clinicAvgCheck
        val baselineProjection = projectionMonths.zip(weights).map { (label, w) ->
            MonthlyPoint(label, baseTotalRev * w)
        }
        val scenarioProjection = projectionMonths.zip(weights).map { (label, w) ->
            MonthlyPoint(label, scenTotalRev * w)
        }

        val withPhone = matched.count { !it.phone.isNullOrBlank() }
        val withoutPhone = audienceCount - withPhone
        val channelStats = if (audienceCount > 0) {
            val phonePct = ((withPhone.toDouble() / audienceCount) * 100).roundToInt()
            listOf(
                ContactChannelStat("Телефон указан", withPhone, phonePct),
                ContactChannelStat("Нет телефона в БД", withoutPhone, (100 - phonePct).coerceAtLeast(0)),
            )
        } else {
            listOf(
                ContactChannelStat("Телефон указан", 0, 0),
                ContactChannelStat("Нет телефона в БД", 0, 0),
            )
        }

        val channelGuidance = if (audienceCount == 0) {
            "В базе пока нет пациентов, подходящих под критерии стратегии."
        } else {
            "Доступен контакт по телефону для $withPhone из $audienceCount пациентов. Email и Push в выгрузке .xls отсутствуют."
        }

        val samplePreview = matched.take(5).map { p ->
            "${p.fullName} • визитов: ${p.visitCount}, давность: ${p.recencyDays} дн."
        }

        StrategyDetail(
            id = row.id,
            strategyKey = row.strategy_key,
            title = row.title,
            subtitle = row.subtitle,
            rationale = row.rationale,
            eligibilityRule = row.eligibility_rule,
            audienceSize = audienceCount,
            evidenceConversion = row.evidence_conversion,
            baselineRate = baselineRate,
            scenarioRate = scenarioRate,
            scenarioAssumptions = row.scenario_assumptions
                .split('\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .ifEmpty {
                    listOf(
                        "Сценарная оценка на основе среднего чека ${"%,.0f".format(clinicAvgCheck).replace(',', ' ')} ₽",
                        "Фактическая конверсия появится после проведения и учёта кампаний",
                    )
                },
            channelGuidance = channelGuidance,
            channelStats = channelStats,
            estimatedExtraRevenueRub = extraRevenue,
            projectionMonths = projectionMonths,
            baselineProjection = baselineProjection,
            scenarioProjection = scenarioProjection,
            recommendedMessage = row.recommended_message,
            exclusions = row.exclusions
                .split('\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() },
            sampleAudiencePreview = samplePreview,
            requiresApproval = row.requires_approval != 0L,
            isApproved = approved,
        )
    }

    override suspend fun approve(id: Long) {
        withContext(Dispatchers.IO) {
            db.marketingQueries.insertApproval(
                strategy_id = id,
                approved_at_epoch_ms = System.currentTimeMillis(),
            )
        }
    }

    override suspend fun saveDraft(id: Long, message: String) {
        withContext(Dispatchers.IO) {
            db.transaction {
                db.marketingQueries.updateStrategyDraftMessage(
                    recommended_message = message,
                    id = id,
                )
                db.marketingQueries.deleteApproval(strategy_id = id)
            }
        }
    }

    override suspend fun createCustomStrategy(input: CustomStrategyInput): Long = withContext(Dispatchers.IO) {
        val ruleParts = buildList {
            if (!input.serviceKeyword.isNullOrBlank()) add("услуга содержит «${input.serviceKeyword.trim()}»")
            add("визитов ≥ ${input.minVisits}")
            if (input.minRecencyDays > 0) add("давность ≥ ${input.minRecencyDays} дн.")
        }
        val key = "custom_${System.currentTimeMillis()}"
        db.marketingQueries.insertStrategy(
            strategy_key = key,
            title = input.title.trim(),
            subtitle = input.subtitle.trim().ifBlank { "Пользовательская стратегия" },
            rationale = input.rationale.trim().ifBlank { "Сформировано сотрудником клиники для целевой коммуникации." },
            eligibility_rule = ruleParts.joinToString("; "),
            audience_size = 0L,
            evidence_conversion = null,
            baseline_rate = 0.10,
            scenario_rate = 0.22,
            scenario_assumptions = "Пользовательский сценарий\nОжидаемая конверсия 22% против базовых 10% (оценка)",
            channel_guidance = null,
            recommended_message = input.recommendedMessage.trim(),
            exclusions = "Требует проверки согласия на коммуникацию перед отправкой",
            requires_approval = 1L,
            is_custom = 1L,
            service_keyword = input.serviceKeyword?.trim()?.takeIf { it.isNotEmpty() },
            min_visits = input.minVisits.toLong().coerceAtLeast(1L),
            min_recency_days = input.minRecencyDays.toLong().coerceAtLeast(0L),
        )
        db.domainPersistenceQueries.lastInsertedRowId().executeAsOne()
    }

    override suspend fun previewAudienceSize(
        serviceKeyword: String?,
        minVisits: Int,
        minRecencyDays: Int,
    ): Int = withContext(Dispatchers.IO) {
        val aggregates = loadPatientAggregates()
        matchAudience(aggregates, null, serviceKeyword, minVisits, minRecencyDays).size
    }

    override suspend fun exportApprovedCampaignCsv(id: Long): String = withContext(Dispatchers.IO) {
        val row = db.marketingQueries.selectStrategyById(id).executeAsOne()
        check(db.marketingQueries.isApproved(id).executeAsOne() > 0L) {
            "Стратегию необходимо одобрить перед экспортом аудитории."
        }
        val aggregates = loadPatientAggregates()
        val matched = matchAudience(
            aggregates = aggregates,
            strategyKey = row.strategy_key,
            keyword = row.service_keyword,
            minVisits = row.min_visits.toInt(),
            minRecencyDays = row.min_recency_days.toInt(),
        )
        buildString {
            appendLine("patient_id;full_name;phone_status;visits;recency_days;strategy")
            matched.forEach { p ->
                val phoneExport = when {
                    p.phone.isNullOrBlank() -> "Не указан"
                    p.phoneVisible == 0L -> p.phone
                    else -> "[скрыт политикой]"
                }
                val safeName = p.fullName.replace(';', ',')
                val safeTitle = row.title.replace(';', ',')
                appendLine("${p.patientId};$safeName;$phoneExport;${p.visitCount};${p.recencyDays};$safeTitle")
            }
        }
    }

    private fun ensureDefaultStrategiesSeeded() {
        val existingCount = db.marketingQueries.countStrategies().executeAsOne()
        if (existingCount > 0L) return
        db.transaction {
            defaultPresets.forEach { preset ->
                db.marketingQueries.insertStrategy(
                    strategy_key = preset.key,
                    title = preset.title,
                    subtitle = preset.subtitle,
                    rationale = preset.rationale,
                    eligibility_rule = preset.eligibilityRule,
                    audience_size = 0L,
                    evidence_conversion = null,
                    baseline_rate = preset.baselineRate,
                    scenario_rate = preset.scenarioRate,
                    scenario_assumptions = preset.assumptions.joinToString("\n"),
                    channel_guidance = null,
                    recommended_message = preset.message,
                    exclusions = preset.exclusions.joinToString("\n"),
                    requires_approval = 1L,
                    is_custom = 0L,
                    service_keyword = preset.keyword,
                    min_visits = preset.minVisits.toLong(),
                    min_recency_days = preset.minRecencyDays.toLong(),
                )
            }
        }
    }

    private fun loadPatientAggregates(): List<PatientEventAggregate> {
        val evalDate = db.domainPersistenceQueries.analyticsEvaluationDate().executeAsOne()
        val evalDays = IsoDateUtil.daysFromEpoch(evalDate) ?: 0L
        val rows = db.domainPersistenceQueries.allPatientServiceEvents().executeAsList()
        if (rows.isEmpty()) return emptyList()

        val byPatient = rows.groupBy { it.patient_id }
        return byPatient.map { (patientId, patientRows) ->
            val first = patientRows.first()
            val fullName = listOfNotNull(
                first.surname.takeIf { it.isNotBlank() },
                first.name.takeIf { it.isNotBlank() },
                first.patronymic?.takeIf { it.isNotBlank() },
            ).joinToString(" ")

            val visitsGrouped = patientRows.groupBy { it.visit_id }
            val visitCount = visitsGrouped.size
            val totalRevenue = visitsGrouped.values.sumOf { it.first().visit_amount ?: 0.0 }
            val latestDate = visitsGrouped.values.maxOfOrNull { it.first().visit_date }.orEmpty()
            val latestDays = IsoDateUtil.daysFromEpoch(latestDate) ?: evalDays
            val recencyDays = (evalDays - latestDays).coerceAtLeast(0L)

            val allServicesLower = patientRows.mapNotNull { it.service_label?.lowercase() }.toSet()
            val latestVisitServices = visitsGrouped.values
                .filter { it.first().visit_date == latestDate }
                .flatMap { list -> list.mapNotNull { it.service_label } }

            val incomplete = ClinicAnalyticsCalculator.isPotentiallyIncompleteTreatment(
                latestVisitServices,
                recencyDays,
            )

            PatientEventAggregate(
                patientId = patientId,
                fullName = fullName,
                phone = first.phone,
                phoneVisible = first.phone_visible,
                ageYears = IsoDateUtil.ageYears(first.date_of_birth, evalDate),
                visitCount = visitCount,
                totalRevenue = totalRevenue,
                recencyDays = recencyDays,
                allServicesLower = allServicesLower,
                latestVisitServices = latestVisitServices,
                potentiallyIncomplete = incomplete,
            )
        }
    }

    private fun matchAudience(
        aggregates: List<PatientEventAggregate>,
        strategyKey: String?,
        keyword: String?,
        minVisits: Int,
        minRecencyDays: Int,
    ): List<PatientEventAggregate> = when (strategyKey) {
        "implants_12m" -> aggregates.filter { p ->
            p.allServicesLower.any { it.contains("имплант") } && p.recencyDays >= 60L
        }
        "caries_6m" -> aggregates.filter { p ->
            p.allServicesLower.any {
                it.contains("гигиен") || it.contains("чистк") || it.contains("кариес") || it.contains("пломб")
            } && p.recencyDays >= 180L
        }
        "regular_care" -> aggregates.filter { it.visitCount >= 2 }
        "one_visit_return" -> aggregates.filter { it.visitCount == 1 && it.recencyDays >= 90L }
        "incomplete_treatment" -> aggregates.filter { it.potentiallyIncomplete }
        "senior_care" -> aggregates.filter { (it.ageYears ?: -1) >= 60 }
        else -> {
            val kw = keyword?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            aggregates.filter { p ->
                p.visitCount >= minVisits &&
                    p.recencyDays >= minRecencyDays &&
                    (kw == null || p.allServicesLower.any { it.contains(kw) })
            }
        }
    }

    private fun iconForKey(key: String?, isCustom: Boolean): StrategyIconKind = when {
        isCustom -> StrategyIconKind.CUSTOM
        key == "implants_12m" -> StrategyIconKind.IMPLANT
        key == "caries_6m" -> StrategyIconKind.SPARKLE
        key == "regular_care" -> StrategyIconKind.HEART
        key == "senior_care" -> StrategyIconKind.SHIELD
        key == "one_visit_return" || key == "incomplete_treatment" -> StrategyIconKind.CLOCK
        else -> StrategyIconKind.SPARKLE
    }
}
