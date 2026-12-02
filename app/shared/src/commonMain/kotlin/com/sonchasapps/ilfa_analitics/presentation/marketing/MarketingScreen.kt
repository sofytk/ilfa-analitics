package com.sonchasapps.ilfa_analitics.presentation.marketing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sonchasapps.ilfa_analitics.domain.analytics.SegmentSlice
import com.sonchasapps.ilfa_analitics.domain.marketing.CustomStrategyInput
import com.sonchasapps.ilfa_analitics.domain.marketing.StrategyDetail
import com.sonchasapps.ilfa_analitics.domain.marketing.StrategyIconKind
import com.sonchasapps.ilfa_analitics.llm.api.LocalModelProgress
import com.sonchasapps.ilfa_analitics.llm.api.LocalModelSetup
import com.sonchasapps.ilfa_analitics.llm.api.LocalModelStatus
import com.sonchasapps.ilfa_analitics.llm.api.LocalTextGenerationClient
import com.sonchasapps.ilfa_analitics.llm.prompt.MarketingPrompts
import com.sonchasapps.ilfa_analitics.presentation.analytics.LoadState
import com.sonchasapps.ilfa_analitics.presentation.analytics.formatRub
import com.sonchasapps.ilfa_analitics.presentation.components.CampaignScenarioChart
import com.sonchasapps.ilfa_analitics.presentation.components.EmptyState
import com.sonchasapps.ilfa_analitics.presentation.components.ErrorState
import com.sonchasapps.ilfa_analitics.presentation.components.LoadingState
import com.sonchasapps.ilfa_analitics.presentation.components.MetricTile
import com.sonchasapps.ilfa_analitics.presentation.components.PageHeader
import com.sonchasapps.ilfa_analitics.presentation.components.PrimaryActionButton
import com.sonchasapps.ilfa_analitics.presentation.components.SegmentDistributionChart
import com.sonchasapps.ilfa_analitics.presentation.components.SoftPanel
import com.sonchasapps.ilfa_analitics.presentation.theme.IlfaColors
import com.sonchasapps.ilfa_analitics.presentation.theme.IlfaSpacing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

@Composable
fun MarketingScreen(
    vm: MarketingViewModel,
    localModelSetup: LocalModelSetup,
    textGenerationClient: LocalTextGenerationClient,
    requestedStrategyKey: String? = null,
    onStrategyKeyHandled: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var showModelSetup by remember { mutableStateOf(false) }
    var showCreateCustom by remember { mutableStateOf(false) }
    var prepareCampaignDetail by remember { mutableStateOf<StrategyDetail?>(null) }
    var generatingDraft by remember { mutableStateOf(false) }
    var generationError by remember { mutableStateOf<String?>(null) }
    var feedbackBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        vm.load(preferredKey = requestedStrategyKey)
        if (requestedStrategyKey != null) onStrategyKeyHandled()
    }
    LaunchedEffect(requestedStrategyKey) {
        if (requestedStrategyKey != null) {
            vm.selectByKey(requestedStrategyKey)
            onStrategyKeyHandled()
        }
    }

    val list by vm.list.collectAsState()
    val detail by vm.detail.collectAsState()
    val selected by vm.selected.collectAsState()
    val draft by vm.draft.collectAsState()

    Column(Modifier.fillMaxSize().padding(horizontal = IlfaSpacing.pageSide)) {
        Spacer(Modifier.height(IlfaSpacing.sm))
        PageHeader("Маркетинговые стратегии") {
            OutlinedButton(
                onClick = { showModelSetup = true },
                shape = RoundedCornerShape(IlfaSpacing.buttonRadius),
            ) { Text("Локальная модель") }
        }
        Spacer(Modifier.height(IlfaSpacing.lg))
        Row(Modifier.fillMaxSize().weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            SoftPanel(Modifier.weight(0.38f).fillMaxHeight()) {
                Text("Готовые стратегии", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                when (val s = list) {
                    LoadState.Initial, LoadState.Loading -> LoadingState()
                    is LoadState.Empty -> EmptyState(s.reason)
                    is LoadState.Error -> ErrorState(s.message)
                    is LoadState.Loaded -> Column(Modifier.fillMaxSize()) {
                        LazyColumn(
                            Modifier.fillMaxWidth().weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(s.value, key = { it.id }) { st ->
                                val isSel = st.id == selected
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isSel) IlfaColors.AccentBluePale else IlfaColors.Surface)
                                        .clickable {
                                            feedbackBanner = null
                                            scope.launch { vm.select(st.id) }
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    StrategyBadge(st.iconKind, selected = isSel)
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            st.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            color = IlfaColors.TextPrimary,
                                        )
                                        if (st.subtitle.isNotBlank()) {
                                            Text(
                                                st.subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = IlfaColors.TextSecondary,
                                            )
                                        }
                                    }
                                    Text(
                                        st.audienceSize.toString(),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                        color = IlfaColors.TextSecondary,
                                    )
                                }
                                HorizontalDivider(color = IlfaColors.BorderSubtle)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(IlfaColors.SurfaceSoft)
                                .border(1.dp, IlfaColors.BorderSubtle, RoundedCornerShape(12.dp))
                                .clickable { showCreateCustom = true }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            StrategyBadge(StrategyIconKind.CUSTOM, selected = false)
                            Text(
                                "Создать свою стратегию",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = IlfaColors.TextPrimary,
                            )
                        }
                    }
                }
            }
            SoftPanel(Modifier.weight(0.62f).fillMaxHeight()) {
                when (val s = detail) {
                    LoadState.Initial, LoadState.Loading -> LoadingState()
                    is LoadState.Empty -> EmptyState(s.reason)
                    is LoadState.Error -> ErrorState(s.message)
                    is LoadState.Loaded -> StrategyDetailView(
                        d = s.value,
                        draft = draft,
                        onDraft = vm::setDraft,
                        onSaveDraft = {
                            scope.launch {
                                vm.saveDraft(s.value.id)
                                feedbackBanner = "Черновик сохранён"
                            }
                        },
                        onApprove = {
                            scope.launch {
                                vm.approve(s.value.id)
                                feedbackBanner = "Стратегия одобрена сотрудником"
                            }
                        },
                        onPrepareCampaign = { prepareCampaignDetail = s.value },
                        onGenerate = {
                            scope.launch {
                                generatingDraft = true
                                generationError = null
                                feedbackBanner = null
                                try {
                                    val result = textGenerationClient.generate(
                                        MarketingPrompts.buildStrategyDraftRequest(
                                            strategyTitle = s.value.title,
                                            strategySubtitle = s.value.subtitle,
                                            eligibilityRule = s.value.eligibilityRule,
                                            audienceSize = s.value.audienceSize,
                                        )
                                    )
                                    if (result.isFallback) {
                                        generationError = result.text
                                    } else {
                                        vm.setDraft(result.text)
                                        feedbackBanner = "Черновик создан встроенной локальной моделью"
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    generationError = "Не удалось создать черновик встроенной моделью."
                                } finally {
                                    generatingDraft = false
                                }
                            }
                        },
                        generatingDraft = generatingDraft,
                        generationError = generationError,
                        feedbackBanner = feedbackBanner,
                    )
                }
            }
        }
        Spacer(Modifier.height(IlfaSpacing.lg))
    }

    if (showModelSetup) {
        LocalModelSetupDialog(localModelSetup) { showModelSetup = false }
    }

    if (showCreateCustom) {
        CreateCustomStrategyDialog(
            onPreviewAudience = { kw, visits, days -> vm.previewCustomAudience(kw, visits, days) },
            onCreate = { input ->
                scope.launch {
                    vm.createCustom(input)
                    showCreateCustom = false
                }
            },
            onDismiss = { showCreateCustom = false },
        )
    }

    prepareCampaignDetail?.let { campaign ->
        PrepareCampaignDialog(
            strategy = campaign,
            draft = draft,
            onApprove = {
                scope.launch {
                    vm.approve(campaign.id)
                    prepareCampaignDetail = null
                    feedbackBanner = "Кампания одобрена и готова к выгрузке"
                }
            },
            onExportCsv = {
                scope.launch {
                    val csv = vm.exportCsv(campaign.id)
                    val chooser = JFileChooser().apply {
                        dialogTitle = "Сохранить список аудитории (CSV)"
                        selectedFile = File("ilfa-campaign-${campaign.id}.csv")
                        fileFilter = FileNameExtensionFilter("CSV (*.csv)", "csv")
                    }
                    if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                        chooser.selectedFile.writeText(csv, Charsets.UTF_8)
                        feedbackBanner = "Список аудитории сохранён: ${chooser.selectedFile.name}"
                        prepareCampaignDetail = null
                    }
                }
            },
            onDismiss = { prepareCampaignDetail = null },
        )
    }
}

@Composable
private fun StrategyBadge(kind: StrategyIconKind, selected: Boolean) {
    val symbol = when (kind) {
        StrategyIconKind.IMPLANT -> "I"
        StrategyIconKind.SPARKLE -> "✦"
        StrategyIconKind.HEART -> "♡"
        StrategyIconKind.SHIELD -> "◈"
        StrategyIconKind.CLOCK -> "◷"
        StrategyIconKind.CUSTOM -> "+"
    }
    Box(
        Modifier.size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) IlfaColors.Canvas else IlfaColors.AccentLavenderPale),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            symbol,
            style = MaterialTheme.typography.titleMedium,
            color = IlfaColors.AccentBlueStrong,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun StrategyDetailView(
    d: StrategyDetail,
    draft: String,
    onDraft: (String) -> Unit,
    onSaveDraft: () -> Unit,
    onApprove: () -> Unit,
    onPrepareCampaign: () -> Unit,
    onGenerate: () -> Unit,
    generatingDraft: Boolean,
    generationError: String?,
    feedbackBanner: String?,
) {
    val clipboard = LocalClipboardManager.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(d.title, style = MaterialTheme.typography.headlineSmall)
                if (d.subtitle.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(d.subtitle, style = MaterialTheme.typography.bodyMedium, color = IlfaColors.TextSecondary)
                }
            }
            PrimaryActionButton("Подготовить кампанию", onClick = onPrepareCampaign)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricTile("Целевая аудитория", d.audienceSize.toString(), modifier = Modifier.weight(1f))
            val convText = d.evidenceConversion?.let { "%.0f%%".format(it * 100) }
                ?: d.scenarioRate?.let { "%.0f%%".format(it * 100) }
                ?: "—"
            MetricTile("Конверсия (оценка)", convText, modifier = Modifier.weight(1f))
            MetricTile(
                "Доп. выручка (оценка)",
                d.estimatedExtraRevenueRub?.let { "≈ ${formatRub(it)}" } ?: "—",
                modifier = Modifier.weight(1f),
            )
        }

        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(IlfaSpacing.smallRadius))
                .background(IlfaColors.SurfaceSoft)
                .padding(14.dp),
        ) {
            Text("Прогноз эффекта", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            CampaignScenarioChart(
                baselinePoints = d.baselineProjection,
                scenarioPoints = d.scenarioProjection,
                modifier = Modifier.fillMaxWidth().height(190.dp),
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(
                Modifier.weight(1f)
                    .clip(RoundedCornerShape(IlfaSpacing.smallRadius))
                    .background(IlfaColors.SurfaceSoft)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Каналы коммуникации", style = MaterialTheme.typography.titleMedium)
                SegmentDistributionChart(
                    slices = d.channelStats.map { SegmentSlice(it.label, it.count.toDouble()) },
                    modifier = Modifier.fillMaxWidth().height(155.dp),
                    centerTitle = d.audienceSize.toString(),
                    centerSubtitle = "пациентов",
                    valueAsCount = true,
                )
            }
            Column(
                Modifier.weight(1f)
                    .clip(RoundedCornerShape(IlfaSpacing.smallRadius))
                    .background(IlfaColors.SurfaceSoft)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Рекомендованный текст", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { clipboard.setText(AnnotatedString(draft)) }) {
                        Text("Копировать")
                    }
                }
                Box(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(IlfaColors.Canvas)
                        .border(1.dp, IlfaColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                ) {
                    BasicTextField(
                        value = draft,
                        onValueChange = onDraft,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = IlfaColors.TextPrimary),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onSaveDraft, shape = RoundedCornerShape(14.dp)) {
                        Text("Сохранить")
                    }
                    OutlinedButton(
                        onClick = onGenerate,
                        enabled = !generatingDraft,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(if (generatingDraft) "Генерация…" else "AI-черновик")
                    }
                }
            }
        }

        LabeledBlock("Правило отбора", d.eligibilityRule)
        if (d.sampleAudiencePreview.isNotEmpty()) {
            LabeledBlock(
                "Примеры из аудитории",
                d.sampleAudiencePreview.joinToString("\n") { "• $it" },
            )
        }
        LabeledBlock("Исключения", d.exclusions.joinToString("\n") { "• $it" })

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (d.isApproved) "Статус: одобрено сотрудником"
                else "Статус: требуется одобрение сотрудником",
                style = MaterialTheme.typography.bodySmall,
                color = if (d.isApproved) IlfaColors.TextPrimary else IlfaColors.TextSecondary,
            )
            if (d.requiresApproval && !d.isApproved) {
                PrimaryActionButton("Одобрить стратегию", onClick = onApprove)
            }
        }
        feedbackBanner?.let {
            Text(it, color = IlfaColors.AccentBlueStrong, style = MaterialTheme.typography.bodyMedium)
        }
        generationError?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun CreateCustomStrategyDialog(
    onPreviewAudience: suspend (String?, Int, Int) -> Int,
    onCreate: (CustomStrategyInput) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var keyword by remember { mutableStateOf("") }
    var minVisitsText by remember { mutableStateOf("1") }
    var minRecencyText by remember { mutableStateOf("90") }
    var message by remember {
        mutableStateOf("Здравствуйте! Приглашаем вас на профилактический осмотр в клинику «Ильфа» в удобное для вас время.")
    }
    var previewCount by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(keyword, minVisitsText, minRecencyText) {
        val visits = minVisitsText.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val days = minRecencyText.toIntOrNull()?.coerceAtLeast(0) ?: 0
        previewCount = onPreviewAudience(keyword, visits, days)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая маркетинговая стратегия") },
        text = {
            Column(
                Modifier.widthIn(min = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название стратегии") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = subtitle,
                    onValueChange = { subtitle = it },
                    label = { Text("Краткое описание") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    label = { Text("Ключевое слово услуги (опционально)") },
                    placeholder = { Text("Например: гигиен, имплант, коронк") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = minVisitsText,
                        onValueChange = { minVisitsText = it.filter(Char::isDigit) },
                        label = { Text("Мин. визитов") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = minRecencyText,
                        onValueChange = { minRecencyText = it.filter(Char::isDigit) },
                        label = { Text("Давность ≥ дней") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Черновик сообщения") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Попадает в аудиторию сейчас: ${previewCount ?: "…"} пациентов",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = IlfaColors.AccentBlueStrong,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.trim().isNotEmpty() && message.trim().isNotEmpty(),
                onClick = {
                    onCreate(
                        CustomStrategyInput(
                            title = title,
                            subtitle = subtitle,
                            rationale = "Пользовательское правило отбора, созданное сотрудником клиники.",
                            serviceKeyword = keyword,
                            minVisits = minVisitsText.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                            minRecencyDays = minRecencyText.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                            recommendedMessage = message,
                        )
                    )
                },
            ) { Text("Создать") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}

@Composable
private fun PrepareCampaignDialog(
    strategy: StrategyDetail,
    draft: String,
    onApprove: () -> Unit,
    onExportCsv: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Подготовка кампании") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Стратегия: ${strategy.title}", fontWeight = FontWeight.Medium)
                Text("Целевая аудитория: ${strategy.audienceSize} пациентов")
                Text("Правило отбора: ${strategy.eligibilityRule}", style = MaterialTheme.typography.bodySmall, color = IlfaColors.TextSecondary)
                Text("Текст на проверку:\n$draft", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            if (!strategy.isApproved) {
                TextButton(onClick = onApprove) { Text("Одобрить") }
            } else {
                TextButton(onClick = onExportCsv, enabled = strategy.audienceSize > 0) {
                    Text("Экспорт CSV")
                }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text("Закрыть") }
            }
        },
    )
}

@Composable
private fun LocalModelSetupDialog(setup: LocalModelSetup, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<LocalModelStatus?>(null) }
    var progress by remember { mutableStateOf<LocalModelProgress?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(true) }
    var downloading by remember { mutableStateOf(false) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    suspend fun refreshStatus() {
        checking = true
        error = null
        try {
            status = setup.status()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = "Не удалось проверить состояние встроенной модели."
        } finally {
            checking = false
        }
    }

    LaunchedEffect(setup) { refreshStatus() }

    AlertDialog(
        onDismissRequest = {
            downloadJob?.cancel()
            onDismiss()
        },
        title = { Text("Встроенная локальная AI-модель") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Qwen2.5 0.5B Instruct (GGUF, llama.cpp внутри приложения, без Ollama).")
                Text(
                    "Данные клиники обрабатываются полностью локально и не передаются во внешние сервисы.",
                    color = IlfaColors.TextSecondary,
                )
                when {
                    checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    status?.modelInstalled == true -> Text("Модель загружена в проект и готова к работе.")
                    downloading -> {
                        Text(progress?.status ?: "Загрузка файла модели…")
                        val current = progress?.completedBytes
                        val total = progress?.totalBytes
                        if (current != null && total != null && total > 0) {
                            LinearProgressIndicator(
                                progress = { (current.toFloat() / total).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text("${formatModelBytes(current)} из ${formatModelBytes(total)}")
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                    }
                    else -> Text("Файл модели отсутствует в папке models/. Можно скачать его прямо сейчас.")
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            if (status?.modelInstalled == false) {
                TextButton(
                    enabled = !downloading,
                    onClick = {
                        downloadJob = scope.launch {
                            downloading = true
                            error = null
                            try {
                                setup.download().collect { progress = it }
                                refreshStatus()
                            } catch (_: CancellationException) {
                                progress = null
                            } catch (_: Exception) {
                                error = "Не удалось загрузить модель. Проверьте подключение и повторите попытку."
                            } finally {
                                downloading = false
                                downloadJob = null
                            }
                        }
                    },
                ) { Text("Скачать модель") }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    downloadJob?.cancel()
                    onDismiss()
                },
            ) { Text(if (downloading) "Отменить" else "Закрыть") }
        },
    )
}

private fun formatModelBytes(bytes: Long): String =
    if (bytes >= 1_000_000_000) "%.1f ГБ".format(bytes / 1_000_000_000.0)
    else "%.0f МБ".format(bytes / 1_000_000.0)

@Composable
private fun LabeledBlock(label: String, text: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = IlfaColors.TextSecondary)
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = IlfaColors.TextPrimary)
    }
}
