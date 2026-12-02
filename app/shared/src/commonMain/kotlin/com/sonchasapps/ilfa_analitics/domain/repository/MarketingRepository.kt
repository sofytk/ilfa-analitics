package com.sonchasapps.ilfa_analitics.domain.repository

import com.sonchasapps.ilfa_analitics.domain.marketing.CustomStrategyInput
import com.sonchasapps.ilfa_analitics.domain.marketing.StrategyDetail
import com.sonchasapps.ilfa_analitics.domain.marketing.StrategySummary

interface MarketingRepository {
    suspend fun strategies(): List<StrategySummary>
    suspend fun detail(id: Long): StrategyDetail
    suspend fun approve(id: Long)
    suspend fun saveDraft(id: Long, message: String)
    suspend fun createCustomStrategy(input: CustomStrategyInput): Long
    suspend fun previewAudienceSize(serviceKeyword: String?, minVisits: Int, minRecencyDays: Int): Int
    suspend fun exportApprovedCampaignCsv(id: Long): String
}
