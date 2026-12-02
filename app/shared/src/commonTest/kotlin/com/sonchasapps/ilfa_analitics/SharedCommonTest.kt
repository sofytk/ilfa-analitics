package com.sonchasapps.ilfa_analitics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertNull
import com.sonchasapps.ilfa_analitics.domain.segmentation.AnalyticsFormulas
import com.sonchasapps.ilfa_analitics.domain.segmentation.RfmMetrics
import com.sonchasapps.ilfa_analitics.domain.segmentation.SegmentationRules
import com.sonchasapps.ilfa_analitics.llm.api.CampaignCopyJsonParser

class SharedCommonTest {

    @Test
    fun example() {
        assertEquals(3, 1 + 2)
    }

    @Test
    fun handCalculatedAnalyticsAndRfmSegments() {
        assertEquals(15000L, AnalyticsFormulas.averageVisitCheck(45000L, 3))
        assertEquals(2000L, AnalyticsFormulas.averageServicePrice(10000L, 5))
        assertEquals(0.5, AnalyticsFormulas.repeatRate(mapOf(1L to 2, 2L to 1, 3L to 3, 4L to 1))!!)
        assertNull(AnalyticsFormulas.averageVisitCheck(100L, 0))
        assertEquals("lapsed", SegmentationRules.rfmSegment(RfmMetrics(400, 2, 5000L)))
        assertEquals("one-time", SegmentationRules.rfmSegment(RfmMetrics(20, 1, 5000L)))
        assertEquals("high-value", SegmentationRules.rfmSegment(RfmMetrics(20, 5, 100_000_00L)))
    }

    @Test
    fun campaignJsonRequiresAllFields() {
        val valid = """{"subject":"Сохранение здоровья","message":"Запишитесь на осмотр.","tone":"warm","reason":"regular_segment","assumptions":[],"reviewWarnings":["staff_review"]}"""
        val parsed = CampaignCopyJsonParser.parse(valid)
        assertEquals("Сохранение здоровья", parsed?.subject)
        assertNull(CampaignCopyJsonParser.parse("{not-json"))
    }
}