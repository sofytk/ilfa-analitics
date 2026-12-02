package com.sonchasapps.ilfa_analitics.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.columnModel
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import com.sonchasapps.ilfa_analitics.domain.analytics.MonthlyPoint
import com.sonchasapps.ilfa_analitics.domain.analytics.SegmentSlice
import com.sonchasapps.ilfa_analitics.presentation.analytics.formatRub
import com.sonchasapps.ilfa_analitics.presentation.theme.IlfaColors
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun RevenueTrendChart(
    points: List<MonthlyPoint>,
    modifier: Modifier = Modifier,
    valueTitle: String = "Выручка, ₽",
    valueSuffix: String = " ₽",
) {
    ChartFrame(modifier) {
        if (points.isEmpty()) {
            EmptyChartNote("Нет финансовых данных за выбранный период")
            return@ChartFrame
        }
        var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
        val producer = remember { CartesianChartModelProducer() }
        LaunchedEffect(points) {
            producer.runTransaction {
                lineModel {
                    series(points.mapIndexed { index, _ -> index }, points.map { it.value })
                }
            }
        }
        val chart = rememberCartesianChart(
            rememberLineCartesianLayer(
                lineProvider = LineCartesianLayer.LineProvider.series(
                    LineCartesianLayer.rememberLine(
                        fill = LineCartesianLayer.LineFill.single(Fill(IlfaColors.AccentBlueStrong)),
                        areaFill = LineCartesianLayer.AreaFill.single(
                            Fill(IlfaColors.AccentBlueStrong.copy(alpha = 0.14f))
                        ),
                    )
                )
            ),
            startAxis = rememberValueAxis(valueTitle, valueSuffix),
            bottomAxis = rememberMonthAxis(points),
        )
        Box(
            Modifier.fillMaxSize().pointerInput(points) {
                detectTapGestures { offset ->
                    val idx = mapTapToIndex(offset.x, size.width.toFloat(), points.size, isColumn = false)
                    selectedIndex = if (selectedIndex == idx) null else idx
                }
            }
        ) {
            CartesianChartHost(chart, producer, Modifier.fillMaxSize())
            selectedIndex?.let { idx ->
                val pt = points[idx]
                ChartTooltipPill(
                    text = "${pt.month}: ${formatRub(pt.value)}",
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
        }
    }
}

@Composable
fun MonthlyVolumeChart(
    points: List<MonthlyPoint>,
    modifier: Modifier = Modifier,
    valueTitle: String = "Количество, шт.",
    valueSuffix: String = " шт.",
) {
    ChartFrame(modifier) {
        if (points.isEmpty()) {
            EmptyChartNote("Нет данных за выбранный период")
            return@ChartFrame
        }
        var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
        val producer = remember { CartesianChartModelProducer() }
        LaunchedEffect(points) {
            producer.runTransaction {
                columnModel {
                    series(points.mapIndexed { index, _ -> index }, points.map { it.value })
                }
            }
        }
        val chart = rememberCartesianChart(
            rememberColumnCartesianLayer(),
            startAxis = rememberValueAxis(valueTitle, valueSuffix),
            bottomAxis = rememberMonthAxis(points),
        )
        Box(
            Modifier.fillMaxSize().pointerInput(points) {
                detectTapGestures { offset ->
                    val idx = mapTapToIndex(offset.x, size.width.toFloat(), points.size, isColumn = true)
                    selectedIndex = if (selectedIndex == idx) null else idx
                }
            }
        ) {
            CartesianChartHost(chart, producer, Modifier.fillMaxSize())
            selectedIndex?.let { idx ->
                val pt = points[idx]
                val formatted = if (valueSuffix.contains("₽")) formatRub(pt.value) else "${pt.value.roundToInt()}$valueSuffix"
                ChartTooltipPill(
                    text = "${pt.month}: $formatted",
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
        }
    }
}

@Composable
fun TopServicesChart(slices: List<SegmentSlice>, modifier: Modifier = Modifier) {
    ChartFrame(modifier) {
        val positive = slices.filter { it.value > 0.0 }.take(6)
        if (positive.isEmpty()) {
            EmptyChartNote("Нет данных по услугам")
            return@ChartFrame
        }
        var selectedIndex by remember(positive) { mutableStateOf<Int?>(null) }
        val points = positive.map { MonthlyPoint(it.label.take(16), it.value) }
        val producer = remember { CartesianChartModelProducer() }
        LaunchedEffect(points) {
            producer.runTransaction {
                columnModel {
                    series(points.mapIndexed { index, _ -> index }, points.map { it.value })
                }
            }
        }
        val chart = rememberCartesianChart(
            rememberColumnCartesianLayer(),
            startAxis = rememberValueAxis("Выручка, ₽", " ₽"),
            bottomAxis = rememberMonthAxis(points, titleText = "Услуга"),
        )
        Box(
            Modifier.fillMaxSize().pointerInput(positive) {
                detectTapGestures { offset ->
                    val idx = mapTapToIndex(offset.x, size.width.toFloat(), positive.size, isColumn = true)
                    selectedIndex = if (selectedIndex == idx) null else idx
                }
            }
        ) {
            CartesianChartHost(chart, producer, Modifier.fillMaxSize())
            selectedIndex?.let { idx ->
                val slice = positive[idx]
                ChartTooltipPill(
                    text = "${slice.label}: ${formatRub(slice.value)}",
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
        }
    }
}

@Composable
fun SegmentDistributionChart(
    slices: List<SegmentSlice>,
    modifier: Modifier = Modifier,
    centerTitle: String? = null,
    centerSubtitle: String? = null,
    showLegend: Boolean = true,
    valueAsCount: Boolean = false,
) {
    ChartFrame(modifier) {
        val positiveSlices = slices.filter { it.value > 0.0 }
        val total = positiveSlices.sumOf { it.value }
        if (positiveSlices.isEmpty() || total <= 0.0) {
            EmptyChartNote("Недостаточно данных для диаграммы")
            return@ChartFrame
        }
        var selectedIndex by remember(positiveSlices) { mutableStateOf<Int?>(null) }
        val palette = listOf(
            IlfaColors.AccentBlueStrong,
            IlfaColors.AccentLavender,
            IlfaColors.SuccessMuted,
            IlfaColors.ChartNeutral,
            IlfaColors.WarningMuted,
        )
        Box(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(
                        Modifier.fillMaxSize().padding(10.dp).pointerInput(positiveSlices) {
                            detectTapGestures { offset ->
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val r = minOf(size.width, size.height) / 2f
                                val dist = hypot(offset.x - cx, offset.y - cy)
                                if (dist < r * 0.28f || dist > r) return@detectTapGestures
                                val angle = ((Math.toDegrees(atan2((offset.y - cy).toDouble(), (offset.x - cx).toDouble())) + 90.0 + 360.0) % 360.0).toFloat()
                                var acc = 0f
                                positiveSlices.forEachIndexed { idx, s ->
                                    val sweep = (s.value / total * 360f).toFloat()
                                    if (angle >= acc && angle <= acc + sweep) {
                                        selectedIndex = if (selectedIndex == idx) null else idx
                                        return@detectTapGestures
                                    }
                                    acc += sweep
                                }
                            }
                        }
                    ) {
                        val diameter = size.minDimension
                        val baseStroke = diameter * 0.24f
                        var start = -90f
                        positiveSlices.forEachIndexed { i, s ->
                            val isSel = selectedIndex == i
                            val strokeW = if (isSel) baseStroke * 1.15f else baseStroke
                            val inset = strokeW / 2f
                            val arcTopLeft = Offset(
                                (size.width - diameter) / 2f + inset,
                                (size.height - diameter) / 2f + inset,
                            )
                            val arcSize = Size(diameter - strokeW, diameter - strokeW)
                            val sweep = (s.value / total * 360f).toFloat()
                            drawArc(
                                color = palette[i % palette.size].copy(
                                    alpha = if (selectedIndex == null || isSel) 1f else 0.45f
                                ),
                                startAngle = start,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Butt),
                            )
                            start += sweep
                        }
                    }
                    if (!centerTitle.isNullOrBlank()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                centerTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = IlfaColors.TextPrimary,
                            )
                            if (!centerSubtitle.isNullOrBlank()) {
                                Text(
                                    centerSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = IlfaColors.TextSecondary,
                                )
                            }
                        }
                    }
                }
                if (showLegend) {
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        positiveSlices.take(5).forEachIndexed { i, slice ->
                            val pct = (slice.value / total * 100.0).roundToInt()
                            val isSel = selectedIndex == i
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) IlfaColors.AccentBluePale else Color.Transparent)
                                    .clickable { selectedIndex = if (isSel) null else i }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        Modifier.size(9.dp).clip(CircleShape)
                                            .background(palette[i % palette.size])
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        slice.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = IlfaColors.TextPrimary,
                                        maxLines = 1,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "$pct%",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Medium,
                                    color = IlfaColors.TextPrimary,
                                )
                            }
                        }
                    }
                }
            }
            selectedIndex?.let { idx ->
                val slice = positiveSlices[idx]
                val pct = (slice.value / total * 100.0).roundToInt()
                val valText = if (valueAsCount) "${slice.value.roundToInt()}" else formatRub(slice.value)
                ChartTooltipPill(
                    text = "${slice.label}: $valText ($pct%)",
                    modifier = Modifier.align(Alignment.TopStart),
                )
            }
        }
    }
}

@Composable
fun CampaignScenarioChart(
    baselinePoints: List<MonthlyPoint>,
    scenarioPoints: List<MonthlyPoint>,
    modifier: Modifier = Modifier,
) {
    ChartFrame(modifier) {
        if (baselinePoints.isEmpty() || scenarioPoints.isEmpty()) {
            EmptyChartNote("Недостаточно данных для оценки сценария")
            return@ChartFrame
        }
        var selectedIndex by remember(scenarioPoints) { mutableStateOf<Int?>(null) }
        val producer = remember { CartesianChartModelProducer() }
        LaunchedEffect(baselinePoints, scenarioPoints) {
            producer.runTransaction {
                lineModel {
                    series(scenarioPoints.mapIndexed { i, _ -> i }, scenarioPoints.map { it.value })
                    series(baselinePoints.mapIndexed { i, _ -> i }, baselinePoints.map { it.value })
                }
            }
        }
        val chart = rememberCartesianChart(
            rememberLineCartesianLayer(
                lineProvider = LineCartesianLayer.LineProvider.series(
                    LineCartesianLayer.rememberLine(
                        fill = LineCartesianLayer.LineFill.single(Fill(IlfaColors.AccentBlueStrong)),
                        areaFill = LineCartesianLayer.AreaFill.single(
                            Fill(IlfaColors.AccentBlueStrong.copy(alpha = 0.14f))
                        ),
                    ),
                    LineCartesianLayer.rememberLine(
                        fill = LineCartesianLayer.LineFill.single(Fill(IlfaColors.ChartNeutral)),
                    ),
                )
            ),
            startAxis = rememberValueAxis("Оценка, ₽", " ₽"),
            bottomAxis = rememberMonthAxis(scenarioPoints, titleText = "Горизонт"),
        )
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendDot(IlfaColors.AccentBlueStrong, "Выручка с рассылкой")
                Spacer(Modifier.width(16.dp))
                LegendDot(IlfaColors.ChartNeutral, "Без рассылки")
            }
            Box(
                Modifier.fillMaxSize().weight(1f).pointerInput(scenarioPoints) {
                    detectTapGestures { offset ->
                        val idx = mapTapToIndex(offset.x, size.width.toFloat(), scenarioPoints.size, isColumn = false)
                        selectedIndex = if (selectedIndex == idx) null else idx
                    }
                }
            ) {
                CartesianChartHost(chart, producer, Modifier.fillMaxSize())
                selectedIndex?.let { idx ->
                    val scen = scenarioPoints[idx]
                    val base = baselinePoints.getOrNull(idx)
                    ChartTooltipPill(
                        text = "${scen.month}: с рассылкой ${formatRub(scen.value)} / без ${base?.let { formatRub(it.value) } ?: "—"}",
                        modifier = Modifier.align(Alignment.TopStart),
                    )
                }
            }
        }
    }
}

private fun mapTapToIndex(tapX: Float, width: Float, count: Int, isColumn: Boolean): Int {
    if (count <= 1 || width <= 0f) return 0
    // Approximate plot area excluding left Y-axis labels.
    val plotLeft = (width * 0.12f).coerceAtMost(84f)
    val plotWidth = (width - plotLeft).coerceAtLeast(1f)
    val fraction = ((tapX - plotLeft) / plotWidth).coerceIn(0f, 0.999f)
    return if (isColumn) {
        (fraction * count).toInt().coerceIn(0, count - 1)
    } else {
        (fraction * (count - 1)).roundToInt().coerceIn(0, count - 1)
    }
}

@Composable
private fun ChartTooltipPill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(IlfaColors.Canvas.copy(alpha = 0.95f))
            .border(1.dp, IlfaColors.AccentBlue, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Medium,
            color = IlfaColors.TextPrimary,
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = IlfaColors.TextSecondary)
    }
}

@Composable
private fun rememberMonthAxis(
    points: List<MonthlyPoint>,
    titleText: String = "Месяц",
) = HorizontalAxis.rememberBottom(
    valueFormatter = remember(points) {
        CartesianValueFormatter { _, value, _ ->
            points.getOrNull(value.roundToInt())?.month ?: value.toInt().toString()
        }
    },
    itemPlacer = remember(points.size) {
        HorizontalAxis.ItemPlacer.aligned(spacing = { ((points.size + 5) / 6).coerceAtLeast(1) })
    },
    titleComponent = rememberAxisLabelComponent(
        style = TextStyle(color = IlfaColors.TextSecondary, fontSize = 10.sp),
        lineCount = 1,
    ),
    title = { titleText },
)

@Composable
private fun rememberValueAxis(
    title: String,
    suffix: String,
) = VerticalAxis.rememberStart(
    valueFormatter = remember {
        CartesianValueFormatter.decimal(
            decimalCount = 0,
            decimalSeparator = ",",
            thousandsSeparator = " ",
            suffix = suffix,
        )
    },
    titleComponent = rememberAxisLabelComponent(
        style = TextStyle(color = IlfaColors.TextSecondary, fontSize = 10.sp),
        lineCount = 1,
    ),
    title = { title },
)

@Composable
private fun EmptyChartNote(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = IlfaColors.TextMuted)
    }
}

@Composable
private fun ChartFrame(modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(IlfaColors.SurfaceSoft)
            .padding(12.dp)
    ) { content() }
}
