package com.sonchasapps.ilfa_analitics.presentation.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sonchasapps.ilfa_analitics.presentation.theme.IlfaColors

enum class Destination(val label: String) {
    Analytics("Аналитика компании"),
    Customers("Клиентская база"),
    Marketing("Маркетинговые стратегии"),
}

@Composable
fun NavigationBar(
    selected: Destination,
    onSelect: (Destination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(28.dp)
    val pillShape = RoundedCornerShape(22.dp)
    val entries = Destination.entries

    // Liquid Glass-inspired capsule: translucent layered surface, inner highlight, fine border, soft shadow.
    // Simulated cross-platform in Compose Desktop without brittle native backdrop-sampling hacks.
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = Color(0x14000000),
                spotColor = Color(0x1A000000),
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xF5FFFFFF),
                        Color(0xE8F6F6F8),
                    )
                )
            )
            .border(1.dp, Color(0x99FFFFFF), shape)
            .border(0.5.dp, IlfaColors.BorderSubtle, shape)
            .padding(5.dp)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionRight -> {
                        val next = (selected.ordinal + 1).coerceAtMost(entries.lastIndex)
                        onSelect(entries[next])
                        true
                    }
                    Key.DirectionLeft -> {
                        val prev = (selected.ordinal - 1).coerceAtLeast(0)
                        onSelect(entries[prev])
                        true
                    }
                    else -> false
                }
            },
    ) {
        val segmentWidth = maxWidth / entries.size
        val pillOffset by animateDpAsState(
            targetValue = segmentWidth * selected.ordinal,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            label = "nav-pill-offset",
        )

        Box(
            Modifier
                .offset(x = pillOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = 2.dp,
                    shape = pillShape,
                    ambientColor = Color(0x14000000),
                    spotColor = Color(0x18000000),
                )
                .clip(pillShape)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            IlfaColors.AccentBluePale,
                            IlfaColors.AccentLavenderPale,
                        )
                    )
                )
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0x77FFFFFF),
                            Color(0x00FFFFFF),
                        )
                    )
                )
                .border(1.dp, Color(0xAAFFFFFF), pillShape),
        )

        Row(
            Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            entries.forEach { dest ->
                val isSelected = dest == selected
                val interaction = remember { MutableInteractionSource() }
                val hovered by interaction.collectIsHoveredAsState()
                var focused by remember { mutableStateOf(false) }
                val hoverOverlay by animateColorAsState(
                    targetValue = if (!isSelected && hovered) Color(0x40EEEEF1) else Color.Transparent,
                    animationSpec = tween(160),
                    label = "nav-hover",
                )
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) IlfaColors.TextPrimary else IlfaColors.TextPrimary.copy(alpha = 0.85f),
                    animationSpec = tween(200),
                    label = "nav-text",
                )

                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(pillShape)
                        .background(hoverOverlay)
                        .then(
                            if (focused) Modifier.border(1.5.dp, IlfaColors.AccentBlueStrong, pillShape)
                            else Modifier
                        )
                        .hoverable(interactionSource = interaction)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                        ) { onSelect(dest) }
                        .focusable(interactionSource = interaction)
                        .onFocusChanged { focused = it.isFocused }
                        .semantics {
                            this.role = Role.Tab
                            this.selected = isSelected
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        dest.label,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        }
    }
}
