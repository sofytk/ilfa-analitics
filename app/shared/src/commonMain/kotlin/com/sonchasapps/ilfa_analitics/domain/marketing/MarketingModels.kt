package com.sonchasapps.ilfa_analitics.domain.marketing

import com.sonchasapps.ilfa_analitics.domain.analytics.MonthlyPoint

enum class StrategyIconKind {
    IMPLANT,
    SPARKLE,
    HEART,
    SHIELD,
    CLOCK,
    CUSTOM,
}

data class StrategySummary(
    val id: Long,
    val strategyKey: String?,
    val title: String,
    val subtitle: String = "",
    val audienceSize: Int = 0,
    val isCustom: Boolean = false,
    val iconKind: StrategyIconKind = StrategyIconKind.CUSTOM,
)

data class ContactChannelStat(
    val label: String,
    val count: Int,
    val sharePercent: Int,
)

data class StrategyDetail(
    val id: Long,
    val strategyKey: String?,
    val title: String,
    val subtitle: String,
    val rationale: String,
    val eligibilityRule: String,
    val audienceSize: Int,
    val evidenceConversion: Double?,
    val baselineRate: Double?,
    val scenarioRate: Double?,
    val scenarioAssumptions: List<String>,
    val channelGuidance: String?,
    val channelStats: List<ContactChannelStat>,
    val estimatedExtraRevenueRub: Double?,
    val projectionMonths: List<String>,
    val baselineProjection: List<MonthlyPoint>,
    val scenarioProjection: List<MonthlyPoint>,
    val recommendedMessage: String,
    val exclusions: List<String>,
    val sampleAudiencePreview: List<String>,
    val requiresApproval: Boolean,
    val isApproved: Boolean,
)

data class CustomStrategyInput(
    val title: String,
    val subtitle: String,
    val rationale: String,
    val serviceKeyword: String?,
    val minVisits: Int,
    val minRecencyDays: Int,
    val recommendedMessage: String,
)
