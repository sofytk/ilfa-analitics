package com.sonchasapps.ilfa_analitics.domain.model

sealed interface DatabaseStatus {
    data object Loading : DatabaseStatus

    data class Ready(
        val databaseLocationLabel: String,
        val schemaVersion: Long,
        val foreignKeysEnabled: Boolean,
    ) : DatabaseStatus

    data class Error(
        val title: String,
        val message: String,
    ) : DatabaseStatus
}

