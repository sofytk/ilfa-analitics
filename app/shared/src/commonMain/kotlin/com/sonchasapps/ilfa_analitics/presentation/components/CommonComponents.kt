package com.sonchasapps.ilfa_analitics.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sonchasapps.ilfa_analitics.presentation.theme.IlfaColors
import com.sonchasapps.ilfa_analitics.presentation.theme.IlfaSpacing

@Composable
fun SoftPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(IlfaSpacing.panelRadius))
            .background(IlfaColors.Surface)
            .border(1.dp, IlfaColors.BorderSubtle, RoundedCornerShape(IlfaSpacing.panelRadius))
            .padding(IlfaSpacing.xl),
        content = content,
    )
}

@Composable
fun PageHeader(title: String, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f, fill = false)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = IlfaColors.TextPrimary)
            if (subtitle != null) {
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = IlfaColors.TextSecondary)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(16.dp))
            trailing()
        }
    }
}

@Composable
fun MetricTile(label: String, value: String, hint: String? = null, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(IlfaSpacing.smallRadius))
            .background(IlfaColors.SurfaceSoft)
            .padding(IlfaSpacing.lg)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = IlfaColors.TextSecondary)
        Spacer(Modifier.height(6.dp))
        Text(
            value,
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Medium,
            color = IlfaColors.TextPrimary,
        )
        if (!hint.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(hint, style = MaterialTheme.typography.labelSmall, color = IlfaColors.TextMuted)
        }
    }
}

@Composable
fun PrimaryActionButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    val shape = RoundedCornerShape(IlfaSpacing.buttonRadius)
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = IlfaColors.TextPrimary,
            disabledContainerColor = IlfaColors.SurfaceSoft,
            disabledContentColor = IlfaColors.TextMuted,
        ),
        contentPadding = PaddingValues(0.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(shape)
                .background(
                    if (enabled) {
                        Brush.horizontalGradient(listOf(IlfaColors.AccentBluePale, IlfaColors.AccentLavenderPale))
                    } else {
                        Brush.horizontalGradient(listOf(IlfaColors.SurfaceSoft, IlfaColors.SurfaceSoft))
                    }
                )
                .border(1.dp, if (enabled) IlfaColors.AccentBlue else IlfaColors.BorderSubtle, shape)
                .padding(horizontal = 22.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun SearchField(query: String, onQueryChange: (String) -> Unit, placeholder: String = "Поиск") {
    OutlinedTextField(
        value = query, onValueChange = onQueryChange, singleLine = true,
        placeholder = { Text(placeholder, color = IlfaColors.TextMuted) },
        shape = RoundedCornerShape(IlfaSpacing.smallRadius),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = IlfaColors.AccentBlue,
            unfocusedBorderColor = IlfaColors.BorderSubtle,
            focusedContainerColor = IlfaColors.Canvas,
            unfocusedContainerColor = IlfaColors.Canvas,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun EmptyState(message: String) = CenterState(message)

@Composable
fun LoadingState(message: String = "Загрузка…") = CenterState(message)

@Composable
fun ErrorState(message: String) = CenterState(message)

@Composable
private fun CenterState(message: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(message, color = IlfaColors.TextSecondary, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun PeriodSelector(
    period: String,
    options: List<String> = listOf("Всё время", "Год", "Квартал", "Месяц"),
    onChange: (String) -> Unit,
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(IlfaSpacing.buttonRadius))
            .background(IlfaColors.SurfaceSoft)
            .border(1.dp, IlfaColors.BorderSubtle, RoundedCornerShape(IlfaSpacing.buttonRadius))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { opt ->
            val selected = opt == period
            Text(
                opt,
                modifier = Modifier
                    .clip(RoundedCornerShape(IlfaSpacing.buttonRadius - 4.dp))
                    .background(if (selected) IlfaColors.AccentBluePale else Color.Transparent)
                    .clickable { onChange(opt) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                color = if (selected) IlfaColors.TextPrimary else IlfaColors.TextSecondary,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
