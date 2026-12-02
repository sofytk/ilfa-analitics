package com.sonchasapps.ilfa_analitics.data.database

import app.cash.sqldelight.db.SqlDriver

data class OpenedDriver(
    val driver: SqlDriver,
    val displayLocation: String,
    val foreignKeysEnabled: Boolean,
    val schemaVersion: Long,
)

interface DatabaseDriverFactory {
    fun openOrCreate(): OpenedDriver
    fun currentEpochMillis(): Long
}

