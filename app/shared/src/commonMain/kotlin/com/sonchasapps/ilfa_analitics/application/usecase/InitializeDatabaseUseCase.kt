package com.sonchasapps.ilfa_analitics.application.usecase

import com.sonchasapps.ilfa_analitics.domain.model.DatabaseStatus
import com.sonchasapps.ilfa_analitics.domain.repository.DatabaseInitializer

class InitializeDatabaseUseCase(
    private val initializer: DatabaseInitializer,
) {
    suspend operator fun invoke(): DatabaseStatus = initializer.initialize()
}

