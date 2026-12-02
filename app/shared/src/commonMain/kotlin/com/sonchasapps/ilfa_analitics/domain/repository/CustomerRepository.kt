package com.sonchasapps.ilfa_analitics.domain.repository

import com.sonchasapps.ilfa_analitics.domain.customers.PatientProfile
import com.sonchasapps.ilfa_analitics.domain.customers.PatientSummary

interface CustomersRepository {
    suspend fun patients(): List<PatientSummary>
    suspend fun profile(id: Long): PatientProfile
}
