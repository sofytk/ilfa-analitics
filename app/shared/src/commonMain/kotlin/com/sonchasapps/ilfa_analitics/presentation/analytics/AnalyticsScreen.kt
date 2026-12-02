package com.sonchasapps.ilfa_analitics.presentation.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sonchasapps.ilfa_analitics.domain.analytics.AnalyticsPeriod
import com.sonchasapps.ilfa_analitics.domain.analytics.AnalyticsSnapshot
import com.sonchasapps.ilfa_analitics.domain.analytics.ClinicAnalytics
import com.sonchasapps.ilfa_analitics.domain.analytics.MonthlyPoint
import com.sonchasapps.ilfa_analitics.domain.analytics.PatientCategoryFilter
import com.sonchasapps.ilfa_analitics.domain.analytics.SegmentSlice
import com.sonchasapps.ilfa_analitics.domain.analytics.ServiceSummary
import com.sonchasapps.ilfa_analitics.presentation.components.EmptyState
import com.sonchasapps.ilfa_analitics.presentation.components.ErrorState
import com.sonchasapps.ilfa_analitics.presentation.components.LoadingState
import com.sonchasapps.ilfa_analitics.presentation.components.MetricTile
import com.sonchasapps.ilfa_analitics.presentation.components.MonthlyVolumeChart
import com.sonchasapps.ilfa_analitics.presentation.components.PageHeader
import com.sonchasapps.ilfa_analitics.presentation.components.PeriodSelector
import com.sonchasapps.ilfa_analitics.presentation.components.RevenueTrendChart
import com.sonchasapps.ilfa_analitics.presentation.components.SearchField
import com.sonchasapps.ilfa_analitics.presentation.components.SegmentDistributionChart
import com.sonchasapps.ilfa_analitics.presentation.components.SoftPanel
import com.sonchasapps.ilfa_analitics.presentation.components.TopServicesChart
import com.sonchasapps.ilfa_analitics.presentation.theme.IlfaColors
import com.sonchasapps.ilfa_analitics.presentation.theme.IlfaSpacing
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class AnalyticsTab(
    val id: String,
    val label: String,
    val content: @Composable () -> Unit,
)

@Composable
fun AnalyticsScreen(vm: AnalyticsViewModel) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { vm.load() }

    val services by vm.services.collectAsState()
    val snapshot by vm.snapshot.collectAsState()
    val clinic by vm.clinic.collectAsState()
    val selectedService by vm.selected.collectAsState()
    val search by vm.search.collectAsState()
    val period by vm.period.collectAsState()
    val category by vm.category.collectAsState()
    var selectedTab by remember { mutableStateOf("overview") }

    val tabs = listOf(
        AnalyticsTab("overview", "Обзор") { ClinicState(clinic) { data -> OverviewTab(data) } },
        AnalyticsTab("segments", "Сегменты и RFM") { ClinicState(clinic) { data -> SegmentTab(data) } },
        AnalyticsTab("cohorts", "Когорты и LTV") { ClinicState(clinic) { data -> CohortTab(data) } },
        AnalyticsTab("services", "Услуги и врачи") { ClinicState(clinic) { data -> ServiceTab(data) } },
        AnalyticsTab("service-detail", "Детализация услуги") {
            ServiceDetailTab(
                services = services,
                snapshot = snapshot,
                selectedService = selectedService,
                search = search,
                onSearch = vm::setSearch,
                onSelect = { scope.launch { vm.select(it) } },
            )
        },
    )

    Column(Modifier.fillMaxSize().padding(horizontal = IlfaSpacing.pageSide)) {
        Spacer(Modifier.height(IlfaSpacing.sm))
        PageHeader("Аналитика компании") {
            PeriodSelector(
                period = period.label,
                options = AnalyticsPeriod.entries.map { it.label },
                onChange = { label ->
                    val chosen = AnalyticsPeriod.entries.first { it.label == label }
                    scope.launch { vm.setPeriod(chosen) }
                },
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tabs.forEach { tab ->
                    val isSelected = selectedTab == tab.id
                    TextButton(
                        onClick = { selectedTab = tab.id },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSelected) IlfaColors.AccentBluePale else IlfaColors.SurfaceSoft),
                    ) {
                        Text(
                            tab.label,
                            color = if (isSelected) IlfaColors.TextPrimary else IlfaColors.TextSecondary,
                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                        )
                    }
                }
            }
            if (selectedTab != "service-detail") {
                CategoryFilterRow(
                    selected = category,
                    onSelect = { chosen -> scope.launch { vm.setCategory(chosen) } },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxSize().weight(1f)) {
            tabs.first { it.id == selectedTab }.content()
        }
        Spacer(Modifier.height(IlfaSpacing.lg))
    }
}

@Composable
fun CategoryFilterRow(
    selected: PatientCategoryFilter,
    onSelect: (PatientCategoryFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(IlfaColors.SurfaceSoft)
            .border(1.dp, IlfaColors.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        PatientCategoryFilter.entries.forEach { item ->
            val isSel = item == selected
            Text(
                item.label,
                modifier = Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (isSel) IlfaColors.AccentLavenderPale else Color.Transparent)
                    .clickable { onSelect(item) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isSel) FontWeight.Medium else FontWeight.Normal,
                color = if (isSel) IlfaColors.TextPrimary else IlfaColors.TextSecondary,
            )
        }
    }
}

@Composable
private fun ClinicState(
    state: LoadState<ClinicAnalytics>,
    content: @Composable (ClinicAnalytics) -> Unit,
) {
    when (state) {
        LoadState.Initial, LoadState.Loading -> LoadingState()
        is LoadState.Empty -> EmptyState(state.reason)
        is LoadState.Error -> ErrorState(state.message)
        is LoadState.Loaded -> {
            if (state.value.visitCount == 0L) {
                EmptyState("Нет визитов для выбранного фильтра. Попробуйте изменить период или категорию.")
            } else {
                content(state.value)
            }
        }
    }
}

@Composable
private fun OverviewTab(data: ClinicAnalytics) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            MetricTile(
                "Выручка за период",
                if (data.financialDataAvailable) formatRub(data.totalRevenue) else "Не указано",
                modifier = Modifier.weight(1f),
            )
            MetricTile("Визитов", data.visitCount.toString(), modifier = Modifier.weight(1f))
            MetricTile("Пациентов", data.patientsWithVisits.toString(), modifier = Modifier.weight(1f))
            MetricTile(
                "Средний чек",
                data.averageVisitCheck?.let(::formatRub) ?: "—",
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                "Реализованный LTV",
                data.averageRealizedLtv?.let(::formatRub) ?: "—",
                modifier = Modifier.weight(1f),
            )
        }
        val incompleteCount = data.segments.getOrNull(3)?.patientCount ?: 0
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            MetricTile(
                "Повторные пациенты",
                data.repeatPatientRate?.let { "%.1f%%".format(it * 100) } ?: "—",
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                "Доля выручки повторных",
                data.repeatRevenueShare?.let { "%.1f%%".format(it * 100) } ?: "—",
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                "Неактивны 365+ дней",
                data.lapsedRate?.let { "%.1f%%".format(it * 100) } ?: "—",
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                "Незавершённое лечение",
                incompleteCount.toString(),
                modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ChartCard(title = "Динамика выручки", modifier = Modifier.weight(1f)) {
                RevenueTrendChart(
                    data.months.filter { it.validAmountVisitCount > 0 }
                        .map { MonthlyPoint(it.month, it.revenue) },
                    Modifier.fillMaxWidth().height(220.dp),
                )
            }
            ChartCard(title = "Количество визитов", modifier = Modifier.weight(1f)) {
                MonthlyVolumeChart(
                    data.months.map { MonthlyPoint(it.month, it.visits.toDouble()) },
                    Modifier.fillMaxWidth().height(220.dp),
                    valueTitle = "Визиты, шт.",
                    valueSuffix = " шт.",
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ChartCard(title = "Топ услуг по выручке", modifier = Modifier.weight(1f)) {
                TopServicesChart(
                    data.services.filter { it.validAmountLineCount > 0 }.take(6)
                        .map { SegmentSlice(it.name, it.revenue) },
                    Modifier.fillMaxWidth().height(215.dp),
                )
            }
            SoftPanel(Modifier.weight(1f)) {
                Text("Сезонность спроса", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                if (data.seasonalityAvailable && data.seasonalityMonths.isNotEmpty()) {
                    val peak = data.seasonalityMonths.maxByOrNull { it.seasonalityIndex }
                    val low = data.seasonalityMonths.minByOrNull { it.seasonalityIndex }
                    Text(
                        "Пик: ${peak?.label ?: "—"} (${peak?.let { "%.2f".format(it.seasonalityIndex) } ?: "—"}) • " +
                            "Спад: ${low?.label ?: "—"} (${low?.let { "%.2f".format(it.seasonalityIndex) } ?: "—"})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = IlfaColors.TextSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    MonthlyVolumeChart(
                        data.seasonalityMonths.map { MonthlyPoint(it.label, it.averageRevenue) },
                        Modifier.fillMaxWidth().height(185.dp),
                        valueTitle = "Ср. выручка, ₽",
                        valueSuffix = " ₽",
                    )
                } else {
                    Box(Modifier.fillMaxWidth().height(185.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "Для оценки сезонности нужно ≥ 12 месяцев (сейчас ${data.months.size}).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = IlfaColors.TextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentTab(data: ClinicAnalytics) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        data.segments.forEach { segment ->
            SoftPanel(Modifier.fillMaxWidth()) {
                Text(segment.name, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricTile("Пациентов", segment.patientCount.toString(), modifier = Modifier.weight(1f))
                    MetricTile(
                        "Выручка",
                        if (segment.financialDataAvailable) formatRub(segment.revenue) else "—",
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        "Доля выручки",
                        segment.revenueShare?.let { "%.1f%%".format(it * 100) } ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        "Средний чек",
                        segment.averageVisitCheck?.let(::formatRub) ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        "Частота",
                        segment.averageVisitFrequency?.let { "%.1f виз.".format(it) } ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        "Давность",
                        segment.averageRecencyDays?.let { "%.0f дн.".format(it) } ?: "—",
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        "Реализованный LTV",
                        if (segment.financialDataAvailable) segment.averageRealizedLtv?.let(::formatRub) ?: "—" else "—",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        SoftPanel(Modifier.fillMaxWidth()) {
            Text("RFM-сегментация", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                data.rfmTiers.forEach { tier ->
                    Column(
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(IlfaSpacing.smallRadius))
                            .background(IlfaColors.SurfaceSoft)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(tier.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            "${tier.patientCount} чел. (${tier.share?.let { "%.0f%%".format(it * 100) } ?: "—"})",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text("Выручка: ${formatRub(tier.revenue)}", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "R: ${tier.averageRecencyDays?.roundToInt() ?: "—"} дн. • F: ${tier.averageFrequency?.let { "%.1f".format(it) } ?: "—"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = IlfaColors.TextSecondary,
                        )
                    }
                }
            }
        }
        ChartCard(title = "Выручка по сегментам", modifier = Modifier.fillMaxWidth()) {
            SegmentDistributionChart(
                data.segments.filter { it.financialDataAvailable }.map { SegmentSlice(it.name, it.revenue) },
                Modifier.fillMaxWidth().height(220.dp),
                centerTitle = formatCompactRub(data.totalRevenue),
                centerSubtitle = "база",
            )
        }
    }
}

@Composable
private fun CohortTab(data: ClinicAnalytics) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ChartCard(title = "Реализованный LTV по месяцу первого визита", modifier = Modifier.fillMaxWidth()) {
            RevenueTrendChart(
                data.cohorts.filter { it.financialDataAvailable }
                    .mapNotNull { cohort -> cohort.averageRealizedLtv?.let { MonthlyPoint(cohort.month, it) } },
                Modifier.fillMaxWidth().height(220.dp),
            )
        }
        data.cohorts.forEach { cohort ->
            SoftPanel(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricTile("Первый визит", cohort.month, modifier = Modifier.weight(1f))
                    MetricTile("Пациентов", cohort.patientCount.toString(), modifier = Modifier.weight(1f))
                    MetricTile("С суммами", cohort.patientsWithRevenue.toString(), modifier = Modifier.weight(1f))
                    MetricTile("Выручка", cohort.realizedRevenue?.let(::formatRub) ?: "—", modifier = Modifier.weight(1f))
                    MetricTile("LTV на пациента", cohort.averageRealizedLtv?.let(::formatRub) ?: "—", modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ServiceTab(data: ClinicAnalytics) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            TableHeading("Услуга", Modifier.weight(2f))
            TableHeading("Выручка, ₽", Modifier.weight(1f))
            TableHeading("Количество", Modifier.weight(1f))
            TableHeading("Визиты", Modifier.weight(1f))
            TableHeading("Средняя цена", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                SoftPanel(Modifier.fillMaxWidth()) {
                    Text("Выручка по врачам", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    data.doctors.forEach { doctor ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Text(doctor.doctor, Modifier.weight(2f), color = IlfaColors.TextPrimary)
                            Text(
                                if (doctor.validAmountVisitCount > 0) formatRub(doctor.revenue) else "—",
                                Modifier.weight(1f),
                                color = IlfaColors.TextPrimary,
                            )
                            Text("${doctor.visits} визитов", Modifier.weight(1f), color = IlfaColors.TextSecondary)
                            Text(
                                doctor.averageCheck?.let(::formatRub) ?: "—",
                                Modifier.weight(1f),
                                color = IlfaColors.TextSecondary,
                            )
                        }
                        HorizontalDivider(color = IlfaColors.BorderSubtle)
                    }
                }
            }
            item {
                ChartCard(title = "Структура выручки по топ-5 услугам", modifier = Modifier.fillMaxWidth()) {
                    SegmentDistributionChart(
                        data.services.filter { it.validAmountLineCount > 0 }.take(5)
                            .map { SegmentSlice(it.name, it.revenue) },
                        Modifier.fillMaxWidth().height(210.dp),
                        centerTitle = formatCompactRub(data.services.take(5).sumOf { it.revenue }),
                        centerSubtitle = "топ-5",
                    )
                }
            }
            items(data.services) { service ->
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(IlfaColors.Surface)
                        .border(1.dp, IlfaColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .padding(14.dp),
                ) {
                    Text(service.name, Modifier.weight(2f), color = IlfaColors.TextPrimary)
                    Text(
                        if (service.validAmountLineCount > 0) formatRub(service.revenue) else "—",
                        Modifier.weight(1f),
                        color = IlfaColors.TextPrimary,
                    )
                    Text(service.quantity.toString(), Modifier.weight(1f), color = IlfaColors.TextPrimary)
                    Text(service.visits.toString(), Modifier.weight(1f), color = IlfaColors.TextPrimary)
                    Text(
                        service.averageUnitPrice?.let(::formatRub) ?: "—",
                        Modifier.weight(1f),
                        color = IlfaColors.TextPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ServiceDetailTab(
    services: LoadState<List<ServiceSummary>>,
    snapshot: LoadState<AnalyticsSnapshot>,
    selectedService: Long?,
    search: String,
    onSearch: (String) -> Unit,
    onSelect: (Long) -> Unit,
) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        SoftPanel(Modifier.weight(0.38f).fillMaxHeight()) {
            Text("Список услуг", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            SearchField(search, onSearch, "Поиск услуги...")
            Spacer(Modifier.height(12.dp))
            when (val state = services) {
                LoadState.Initial, LoadState.Loading -> LoadingState()
                is LoadState.Empty -> EmptyState(state.reason)
                is LoadState.Error -> ErrorState(state.message)
                is LoadState.Loaded -> {
                    val grouped = remember(state.value, search) {
                        state.value
                            .filter { it.name.contains(search, ignoreCase = true) }
                            .sortedBy { it.name.lowercase() }
                            .groupBy { it.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "#" }
                    }
                    if (grouped.isEmpty()) {
                        EmptyState("Услуги по запросу не найдены")
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            grouped.forEach { (letter, itemsInGroup) ->
                                item(key = "header-$letter") {
                                    Text(
                                        letter,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = IlfaColors.TextPrimary,
                                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp, start = 4.dp),
                                    )
                                }
                                items(itemsInGroup, key = { it.id }) { service ->
                                    val isSelected = service.id == selectedService
                                    Column {
                                        Text(
                                            service.name,
                                            Modifier.fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (isSelected) IlfaColors.AccentBluePale else IlfaColors.Surface)
                                                .clickable { onSelect(service.id) }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            color = IlfaColors.TextPrimary,
                                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                        )
                                        HorizontalDivider(color = IlfaColors.BorderSubtle)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        SoftPanel(Modifier.weight(0.62f).fillMaxHeight()) {
            when (val state = snapshot) {
                LoadState.Initial, LoadState.Loading -> LoadingState()
                is LoadState.Empty -> EmptyState(state.reason)
                is LoadState.Error -> ErrorState(state.message)
                is LoadState.Loaded -> ServiceSnapshot(state.value)
            }
        }
    }
}

@Composable
private fun ServiceSnapshot(data: AnalyticsSnapshot) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(data.service?.name ?: "Аналитика услуги", style = MaterialTheme.typography.headlineSmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricTile("Количество", data.totalQuantity.toString(), modifier = Modifier.weight(1f))
            MetricTile(
                "Повторяемость",
                data.repeatRate?.expr?.let { "%.0f%%".format(it * 100) } ?: "—",
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                "Средний чек",
                data.averageCheck?.AVG?.let(::formatRub) ?: "—",
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                "Выручка",
                data.revenue?.SUM?.let(::formatRub) ?: "—",
                modifier = Modifier.weight(1f),
            )
        }
        ChartCard(title = "Динамика выручки", modifier = Modifier.fillMaxWidth()) {
            RevenueTrendChart(data.monthlyRevenue, Modifier.fillMaxWidth().height(200.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ChartCard(title = "Количество оказаний", modifier = Modifier.weight(1f)) {
                MonthlyVolumeChart(
                    data.monthlyVolume,
                    Modifier.fillMaxWidth().height(195.dp),
                    valueTitle = "Оказания, шт.",
                    valueSuffix = " шт.",
                )
            }
            ChartCard(title = "Структура выручки", modifier = Modifier.weight(1f)) {
                SegmentDistributionChart(
                    slices = data.distribution,
                    modifier = Modifier.fillMaxWidth().height(195.dp),
                    centerTitle = data.revenue?.SUM?.let(::formatCompactRub) ?: "—",
                    centerSubtitle = "выручка",
                )
            }
        }
    }
}

@Composable
private fun ChartCard(
    title: String,
    modifier: Modifier = Modifier,
    chart: @Composable () -> Unit,
) {
    SoftPanel(modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        chart()
    }
}

@Composable
private fun TableHeading(value: String, modifier: Modifier) {
    Text(value, modifier, style = MaterialTheme.typography.labelMedium, color = IlfaColors.TextSecondary)
}

internal fun formatRub(v: Double): String =
    "%,.0f ₽".format(v).replace(',', ' ')

internal fun formatCompactRub(v: Double): String = when {
    v >= 1_000_000.0 -> "%.1f млн ₽".format(v / 1_000_000.0).replace('.', ',')
    v >= 10_000.0 -> "%.0f тыс. ₽".format(v / 1_000.0)
    else -> formatRub(v)
}
