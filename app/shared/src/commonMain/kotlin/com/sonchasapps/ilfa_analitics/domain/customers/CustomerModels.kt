package com.sonchasapps.ilfa_analitics.domain.customers

import com.ilfa.data.database.HistoricalRevenue
import com.ilfa.data.database.LastVisit

data class PatientSummary(
    val id: Long,
    val fullName: String,
    val initials: String,
    val segment: String = "Один визит",
)

data class VisitRecord(
    val dateIso: String,
    val time: String,
    val doctor: String?,
    val services: List<String>,
    val amount: Double?,
)

data class PatientProfile(
    val id: Long,
    val surname: String,
    val name: String,
    val patronymic: String?,
    val dateOfBirth: String?,
    val gender: String?,
    val phone: String?,
    val phoneVisible: Long,
    val historicalRevenue: HistoricalRevenue?,
    val visitCount: Int,
    val lastVisitIso: LastVisit?,
    val frequentService: String?,
    val segment: String?,
    val visits: List<VisitRecord>,
    val ageYears: Int? = null,
    val averageIntervalDays: Double? = null,
    val personalRecommendation: String? = null,
    val recommendedStrategyKey: String? = null,
)
