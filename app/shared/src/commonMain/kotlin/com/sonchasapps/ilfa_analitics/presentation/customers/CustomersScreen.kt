package com.sonchasapps.ilfa_analitics.presentation.customers

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sonchasapps.ilfa_analitics.domain.analytics.PatientCategoryFilter
import com.sonchasapps.ilfa_analitics.domain.customers.PatientProfile
import com.sonchasapps.ilfa_analitics.domain.importing.ImportPreview
import com.sonchasapps.ilfa_analitics.domain.importing.ImportPreviewStep
import com.sonchasapps.ilfa_analitics.domain.importing.ImportProgress
import com.sonchasapps.ilfa_analitics.domain.importing.ImportWorkflow
import com.sonchasapps.ilfa_analitics.domain.model.IsoDateUtil
import com.sonchasapps.ilfa_analitics.presentation.analytics.CategoryFilterRow
import com.sonchasapps.ilfa_analitics.presentation.analytics.LoadState
import com.sonchasapps.ilfa_analitics.presentation.analytics.formatRub
import com.sonchasapps.ilfa_analitics.presentation.components.EmptyState
import com.sonchasapps.ilfa_analitics.presentation.components.ErrorState
import com.sonchasapps.ilfa_analitics.presentation.components.LoadingState
import com.sonchasapps.ilfa_analitics.presentation.components.PageHeader
import com.sonchasapps.ilfa_analitics.presentation.components.PrimaryActionButton
import com.sonchasapps.ilfa_analitics.presentation.components.SearchField
import com.sonchasapps.ilfa_analitics.presentation.components.SoftPanel
import com.sonchasapps.ilfa_analitics.presentation.theme.IlfaColors
import com.sonchasapps.ilfa_analitics.presentation.theme.IlfaSpacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun CustomersScreen(
    vm: CustomersViewModel,
    importWorkflow: ImportWorkflow,
    firstRun: Boolean,
    onImportFinished: suspend () -> Unit,
    onOpenStrategy: (String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { vm.load() }
    val list by vm.list.collectAsState()
    val profile by vm.profile.collectAsState()
    val selected by vm.selected.collectAsState()
    val search by vm.search.collectAsState()
    val category by vm.category.collectAsState()
    var selectedPaths by remember { mutableStateOf(emptyList<String>()) }
    var preview by remember { mutableStateOf<ImportPreview?>(null) }
    var progress by remember { mutableStateOf<ImportProgress?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var operationJob by remember { mutableStateOf<Job?>(null) }

    fun chooseFiles() {
        operationJob = scope.launch {
            busy = true
            error = null
            preview = null
            progress = null
            try {
                val paths = importWorkflow.chooseFiles()
                if (paths.isEmpty()) return@launch
                selectedPaths = paths
                importWorkflow.preview(paths).collect { step ->
                    when (step) {
                        is ImportPreviewStep.Progress -> progress = step.progress
                        is ImportPreviewStep.Ready -> preview = step.preview
                    }
                }
            } catch (cancelled: CancellationException) {
                progress = null
            } catch (_: Exception) {
                error = "Не удалось подготовить импорт. Проверьте доступ к выбранным файлам и повторите попытку."
            } finally {
                busy = false
                operationJob = null
            }
        }
    }

    fun commitImport() {
        val paths = selectedPaths
        operationJob = scope.launch {
            busy = true
            error = null
            try {
                importWorkflow.commit(paths).collect {
                    progress = it
                    if (it.completed && it.failedFiles > 0) {
                        error = "Импорт завершён частично: загружено ${it.importedFiles}, ошибок ${it.failedFiles}."
                    }
                }
                preview = null
                onImportFinished()
            } catch (cancelled: CancellationException) {
                progress = null
            } catch (_: Exception) {
                error = "Импорт не завершён. Проверьте доступ к файлам и повторите попытку."
            } finally {
                busy = false
                operationJob = null
            }
        }
    }

    val showImportPrompt = when (val state = list) {
        LoadState.Initial, LoadState.Loading -> firstRun
        is LoadState.Empty -> true
        is LoadState.Loaded -> state.value.isEmpty()
        is LoadState.Error -> false
    }

    Column(Modifier.fillMaxSize().padding(horizontal = IlfaSpacing.pageSide)) {
        Spacer(Modifier.height(IlfaSpacing.sm))
        PageHeader("Список клиентов") {
            PrimaryActionButton("Загрузка данных", onClick = ::chooseFiles, enabled = !busy)
        }
        Spacer(Modifier.height(IlfaSpacing.lg))
        if (showImportPrompt) {
            ImportPrompt(busy = busy, progress = progress, onChoose = ::chooseFiles)
        } else {
            Row(Modifier.fillMaxSize().weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                SoftPanel(Modifier.weight(0.42f).fillMaxHeight()) {
                    SearchField(search, { vm.setSearch(it) }, "Поиск по ФИО...")
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        CategoryFilterRow(
                            selected = category,
                            onSelect = vm::setCategory,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    when (val s = list) {
                        LoadState.Initial, LoadState.Loading -> LoadingState()
                        is LoadState.Empty -> ImportPrompt(busy, progress, ::chooseFiles)
                        is LoadState.Error -> ErrorState(s.message)
                        is LoadState.Loaded -> {
                            val grouped = remember(s.value, search, category) {
                                s.value
                                    .filter { p ->
                                        p.fullName.contains(search, ignoreCase = true) &&
                                            matchesCategory(p.segment, category)
                                    }
                                    .sortedBy { it.fullName.lowercase() }
                                    .groupBy { it.fullName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "#" }
                            }
                            if (grouped.isEmpty()) {
                                EmptyState("Пациенты по фильтру не найдены")
                            } else {
                                LazyColumn(Modifier.fillMaxSize()) {
                                    grouped.forEach { (letter, patients) ->
                                        item(key = "letter-$letter") {
                                            Text(
                                                letter,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = IlfaColors.TextPrimary,
                                                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp, start = 4.dp),
                                            )
                                        }
                                        items(patients, key = { it.id }) { p ->
                                            val isSel = p.id == selected
                                            Column {
                                                Row(
                                                    Modifier.fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(if (isSel) IlfaColors.AccentBluePale else IlfaColors.Surface)
                                                        .clickable { scope.launch { vm.select(p.id) } }
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Text(
                                                        p.fullName,
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        fontWeight = if (isSel) FontWeight.Medium else FontWeight.Normal,
                                                        color = IlfaColors.TextPrimary,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Text(
                                                        p.segment,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = IlfaColors.TextSecondary,
                                                    )
                                                }
                                                HorizontalDivider(color = IlfaColors.BorderSubtle)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                SoftPanel(Modifier.weight(0.58f).fillMaxHeight()) {
                    when (val s = profile) {
                        LoadState.Initial, LoadState.Loading -> LoadingState()
                        is LoadState.Empty -> EmptyState(s.reason)
                        is LoadState.Error -> ErrorState(s.message)
                        is LoadState.Loaded -> ProfileView(s.value, onOpenStrategy)
                    }
                }
            }
        }
        Spacer(Modifier.height(IlfaSpacing.lg))
    }

    if (busy && preview == null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Подготовка импорта") },
            text = {
                Column {
                    Text(progress?.let { "${it.phase}: ${it.processed} из ${it.total}" } ?: "Выберите файлы или папку.")
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = { operationJob?.cancel() }) { Text("Отменить") }
            },
        )
    }

    preview?.let { report ->
        AlertDialog(
            onDismissRequest = { if (!busy) preview = null },
            title = { Text("Предпросмотр импорта") },
            text = {
                Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                    Text("Найдено файлов: ${report.discovered}")
                    Text("Готово к импорту: ${report.ready}")
                    Text("Уже загружено: ${report.skipped}")
                    Text("С ошибками: ${report.failed}")
                    Text("Пациентов в данных: ${report.newPatients + report.existingPatients}")
                    Text("Визитов: ${report.visits}")
                    Text("Строк услуг: ${report.serviceLines}")
                    Text("Предупреждений: ${report.warningCount}; ошибок: ${report.errorCount}")
                    report.issues.take(12).forEach { issue ->
                        Text(
                            "${localizedImportIssue(issue.code)}${issue.sheetRow?.let { " — строка $it" }.orEmpty()}",
                            color = IlfaColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (busy && progress != null) {
                        Spacer(Modifier.height(12.dp))
                        Text("${progress?.phase}: ${progress?.processed} из ${progress?.total}")
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = ::commitImport, enabled = !busy && report.ready > 0) {
                    Text("Импортировать")
                }
            },
            dismissButton = {
                TextButton(onClick = { if (busy) operationJob?.cancel() else preview = null }) {
                    Text(if (busy) "Отменить" else "Закрыть")
                }
            },
        )
    }

    error?.let { message ->
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("Ошибка импорта") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("Понятно") } },
        )
    }
}

private fun matchesCategory(segment: String, filter: PatientCategoryFilter): Boolean = when (filter) {
    PatientCategoryFilter.ALL -> true
    PatientCategoryFilter.REGULAR -> segment == "Постоянный клиент"
    PatientCategoryFilter.ONE_VISIT -> segment == "Один визит"
    PatientCategoryFilter.LAPSED -> segment == "Неактивен 365+ дн."
    PatientCategoryFilter.INCOMPLETE -> segment == "Незавершённое лечение"
}

private fun localizedImportIssue(code: String): String = when (code) {
    "FILE_READ_FAILED" -> "Не удалось прочитать файл"
    "WORKBOOK_PARSE_FAILED" -> "Не удалось разобрать книгу Excel"
    "LAYOUT_NOT_FOUND" -> "Не распознана структура листа"
    "REQUIRED_HEADERS_MISSING" -> "Не найдены обязательные заголовки"
    "REQUIRED_FIELD_INVALID" -> "Не заполнено обязательное поле"
    "PATIENT_NAME_MISSING" -> "Не указано имя пациента"
    "VISIT_DATE_INVALID" -> "Не удалось распознать дату визита"
    "SERVICE_COLUMN_MISSING" -> "Не найдена колонка услуг"
    "REPEATED_HEADER_SKIPPED" -> "Повторный заголовок таблицы пропущен"
    "QUANTITY_INVALID_DEFAULTED" -> "Количество не распознано; применено значение 1"
    "AMOUNT_MISSING_OR_INVALID" -> "Не распознана сумма услуги"
    "BLANK_SERVICE" -> "Пустая строка услуги"
    "NO_SERVICE_LINES" -> "В книге не найдены услуги визита"
    "FILE_TRANSACTION_FAILED" -> "Не удалось сохранить файл целиком"
    else -> "Требуется проверка файла"
}

@Composable
private fun ImportPrompt(busy: Boolean, progress: ImportProgress?, onChoose: () -> Unit) {
    SoftPanel(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier.widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Данные ещё не загружены", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Выберите папку с файлами визитов или несколько файлов .xls. Перед сохранением можно проверить состав импорта.",
                    color = IlfaColors.TextSecondary,
                )
                Spacer(Modifier.height(20.dp))
                PrimaryActionButton("Выбрать файлы или папку", onClick = onChoose, enabled = !busy)
                if (busy) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        progress?.let { "${it.phase}: ${it.processed} из ${it.total}" } ?: "Подготовка файлов…",
                        color = IlfaColors.TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileView(
    p: PatientProfile,
    onOpenStrategy: (String) -> Unit,
) {
    val fullName = "${p.surname} ${p.name} ${p.patronymic ?: ""}".trim()
    val initials = buildString {
        p.surname.firstOrNull()?.let(::append)
        p.name.firstOrNull()?.let(::append)
    }.uppercase()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                Modifier.size(88.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(IlfaColors.SurfaceSoft)
                    .border(1.dp, IlfaColors.BorderSubtle, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    initials.ifBlank { "П" },
                    style = MaterialTheme.typography.headlineSmall,
                    color = IlfaColors.TextSecondary,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(fullName, style = MaterialTheme.typography.headlineSmall, color = IlfaColors.TextPrimary)
                Spacer(Modifier.height(2.dp))
                ProfileKeyValue("Возраст", p.ageYears?.let { formatAgeYears(it) } ?: "Не указано")
                ProfileKeyValue("Дата рождения", IsoDateUtil.formatRu(p.dateOfBirth))
                ProfileKeyValue("Пол", p.gender ?: "Не указано")
                ProfileKeyValue(
                    "Телефон",
                    if (p.phoneVisible == 0L) (p.phone ?: "Не указано") else "Скрыт",
                )
            }
            Column(
                Modifier.widthIn(min = 170.dp).padding(start = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SideSummaryItem(
                    label = "Сумма расходов",
                    value = p.historicalRevenue?.SUM?.let(::formatRub) ?: "Не указано",
                )
                SideSummaryItem(label = "Количество визитов", value = p.visitCount.toString())
                SideSummaryItem(label = "Последний визит", value = IsoDateUtil.formatRu(p.lastVisitIso?.MAX))
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier.weight(1f)
                    .clip(RoundedCornerShape(IlfaSpacing.smallRadius))
                    .background(IlfaColors.SurfaceSoft)
                    .padding(14.dp),
            ) {
                Text("Сегмент пациента", style = MaterialTheme.typography.labelSmall, color = IlfaColors.TextSecondary)
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(IlfaColors.AccentLavenderPale)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        p.segment ?: "Не определён",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = IlfaColors.TextPrimary,
                    )
                }
            }
            Column(
                Modifier.weight(1f)
                    .clip(RoundedCornerShape(IlfaSpacing.smallRadius))
                    .background(IlfaColors.SurfaceSoft)
                    .padding(14.dp),
            ) {
                Text(
                    "Средний интервал между визитами",
                    style = MaterialTheme.typography.labelSmall,
                    color = IlfaColors.TextSecondary,
                )
                Spacer(Modifier.height(8.dp))
                val intervalText = when {
                    p.averageIntervalDays != null -> {
                        val months = p.averageIntervalDays / 30.4
                        if (months >= 1.0) "%.1f мес.".format(months).replace('.', ',')
                        else "%.0f дн.".format(p.averageIntervalDays)
                    }
                    p.visitCount == 1 -> "Один визит"
                    else -> "Не указано"
                }
                Text(
                    intervalText,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = IlfaColors.TextPrimary,
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Text("История визитов", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(IlfaSpacing.smallRadius))
                .background(IlfaColors.SurfaceSoft)
                .border(1.dp, IlfaColors.BorderSubtle, RoundedCornerShape(IlfaSpacing.smallRadius))
                .padding(12.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Text("Дата визита", Modifier.weight(0.9f), style = MaterialTheme.typography.labelSmall, color = IlfaColors.TextSecondary)
                Text("Услуги", Modifier.weight(2.0f), style = MaterialTheme.typography.labelSmall, color = IlfaColors.TextSecondary)
                Text("Врач", Modifier.weight(1.2f), style = MaterialTheme.typography.labelSmall, color = IlfaColors.TextSecondary)
                Text("Сумма", Modifier.weight(0.9f), style = MaterialTheme.typography.labelSmall, color = IlfaColors.TextSecondary)
            }
            HorizontalDivider(color = IlfaColors.Divider)
            if (p.visits.isEmpty()) {
                Text("Не указано", color = IlfaColors.TextMuted, modifier = Modifier.padding(top = 8.dp))
            } else {
                p.visits.forEach { v ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            IsoDateUtil.formatRu(v.dateIso),
                            Modifier.weight(0.9f),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        )
                        Text(
                            v.services.joinToString(", ").ifBlank { "Не указано" },
                            Modifier.weight(2.0f).padding(end = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            v.doctor ?: "Не указан",
                            Modifier.weight(1.2f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = IlfaColors.TextSecondary,
                        )
                        Text(
                            v.amount?.let(::formatRub) ?: "—",
                            Modifier.weight(0.9f),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    HorizontalDivider(color = IlfaColors.BorderSubtle)
                }
            }
        }

        if (!p.personalRecommendation.isNullOrBlank()) {
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(IlfaSpacing.smallRadius))
                    .background(IlfaColors.AccentLavenderPale.copy(alpha = 0.7f))
                    .border(1.dp, IlfaColors.AccentLavender, RoundedCornerShape(IlfaSpacing.smallRadius))
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        "✦ Персональные рекомендации",
                        style = MaterialTheme.typography.titleMedium,
                        color = IlfaColors.TextPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        p.personalRecommendation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = IlfaColors.TextSecondary,
                    )
                }
                OutlinedButton(
                    onClick = { onOpenStrategy(p.recommendedStrategyKey ?: "regular_care") },
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Text("Подробнее")
                }
            }
        }
    }
}

@Composable
private fun ProfileKeyValue(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$label:", style = MaterialTheme.typography.bodyMedium, color = IlfaColors.TextSecondary, modifier = Modifier.width(120.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = IlfaColors.TextPrimary)
    }
}

@Composable
private fun SideSummaryItem(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = IlfaColors.TextSecondary)
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = IlfaColors.TextPrimary,
        )
    }
}

private fun formatAgeYears(age: Int): String {
    val mod100 = age % 100
    val mod10 = age % 10
    val unit = when {
        mod100 in 11..14 -> "лет"
        mod10 == 1 -> "год"
        mod10 in 2..4 -> "года"
        else -> "лет"
    }
    return "$age $unit"
}
