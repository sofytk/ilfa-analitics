package com.sonchasapps.ilfa_analitics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.sonchasapps.ilfa_analitics.domain.importing.ImportWorkflow
import com.sonchasapps.ilfa_analitics.llm.api.LocalModelSetup
import com.sonchasapps.ilfa_analitics.llm.api.LocalTextGenerationClient
import com.sonchasapps.ilfa_analitics.presentation.analytics.AnalyticsScreen
import com.sonchasapps.ilfa_analitics.presentation.analytics.AnalyticsViewModel
import com.sonchasapps.ilfa_analitics.presentation.customers.CustomersScreen
import com.sonchasapps.ilfa_analitics.presentation.customers.CustomersViewModel
import com.sonchasapps.ilfa_analitics.presentation.marketing.MarketingScreen
import com.sonchasapps.ilfa_analitics.presentation.marketing.MarketingViewModel
import com.sonchasapps.ilfa_analitics.presentation.navigation.Destination
import com.sonchasapps.ilfa_analitics.presentation.navigation.NavigationBar
import com.sonchasapps.ilfa_analitics.presentation.theme.IlfaColors
import com.sonchasapps.ilfa_analitics.presentation.theme.IlfaSpacing
import com.sonchasapps.ilfa_analitics.presentation.theme.IlfaTheme

@Composable
fun App(
    analyticsVm: AnalyticsViewModel,
    customersVm: CustomersViewModel,
    marketingVm: MarketingViewModel,
    importWorkflow: ImportWorkflow,
    localModelSetup: LocalModelSetup,
    textGenerationClient: LocalTextGenerationClient,
    hasImportedData: Boolean,
) {
    IlfaTheme {
        var hasData by remember { mutableStateOf(hasImportedData) }
        var dest by remember {
            mutableStateOf(if (hasData) Destination.Analytics else Destination.Customers)
        }
        var pendingStrategyKey by remember { mutableStateOf<String?>(null) }

        Surface(color = IlfaColors.Canvas) {
            Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(IlfaSpacing.lg))
                Box(Modifier.padding(horizontal = IlfaSpacing.pageSide)) {
                    NavigationBar(dest, onSelect = { dest = it })
                }
                Spacer(Modifier.height(IlfaSpacing.md))
                AnimatedContent(
                    targetState = dest,
                    modifier = Modifier.fillMaxSize().weight(1f),
                    transitionSpec = {
                        val forward = targetState.ordinal >= initialState.ordinal
                        val enterOffset = { fullWidth: Int ->
                            if (forward) (fullWidth * 0.05f).toInt() else -(fullWidth * 0.05f).toInt()
                        }
                        val exitOffset = { fullWidth: Int ->
                            if (forward) -(fullWidth * 0.05f).toInt() else (fullWidth * 0.05f).toInt()
                        }
                        (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(220, easing = FastOutSlowInEasing), enterOffset))
                            .togetherWith(
                                fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                                    slideOutHorizontally(tween(180, easing = FastOutSlowInEasing), exitOffset)
                            )
                    },
                    label = "screen-switch",
                ) { currentDest ->
                    when (currentDest) {
                        Destination.Analytics -> AnalyticsScreen(analyticsVm)
                        Destination.Customers -> CustomersScreen(
                            vm = customersVm,
                            importWorkflow = importWorkflow,
                            firstRun = !hasData,
                            onImportFinished = {
                                hasData = true
                                analyticsVm.load()
                                customersVm.load()
                                marketingVm.load()
                            },
                            onOpenStrategy = { strategyKey ->
                                pendingStrategyKey = strategyKey
                                dest = Destination.Marketing
                            },
                        )
                        Destination.Marketing -> MarketingScreen(
                            vm = marketingVm,
                            localModelSetup = localModelSetup,
                            textGenerationClient = textGenerationClient,
                            requestedStrategyKey = pendingStrategyKey,
                            onStrategyKeyHandled = { pendingStrategyKey = null },
                        )
                    }
                }
            }
        }
    }
}
