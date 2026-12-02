package com.sonchasapps.ilfa_analitics.domain.repository

import com.sonchasapps.ilfa_analitics.domain.model.DatabaseStatus

interface DatabaseInitializer {
    suspend fun initialize(): DatabaseStatus
}

