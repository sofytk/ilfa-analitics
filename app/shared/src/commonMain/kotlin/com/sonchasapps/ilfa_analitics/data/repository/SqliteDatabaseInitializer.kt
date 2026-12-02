package com.sonchasapps.ilfa_analitics.data.repository

import com.sonchasapps.ilfa_analitics.data.database.DatabaseDriverFactory
import com.sonchasapps.ilfa_analitics.data.database.IlfaDatabase
import com.sonchasapps.ilfa_analitics.domain.model.DatabaseStatus
import com.sonchasapps.ilfa_analitics.domain.repository.DatabaseInitializer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SqliteDatabaseInitializer(
    private val driverFactory: DatabaseDriverFactory,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DatabaseInitializer {

    override suspend fun initialize(): DatabaseStatus = withContext(ioDispatcher) {
        try {
            val opened = driverFactory.openOrCreate()
            val db = IlfaDatabase(opened.driver)
            db.appMetadataQueries.upsertMeta(
                meta_key = META_BOOTSTRAP_KEY,
                meta_value = "schema_v${opened.schemaVersion}",
                updated_at_epoch_ms = driverFactory.currentEpochMillis(),
            )
            val persisted = db.appMetadataQueries
                .selectByKey(META_BOOTSTRAP_KEY)
                .executeAsOneOrNull()
            opened.driver.close()

            if (persisted == null) {
                return@withContext DatabaseStatus.Error(
                    title = "Не удалось проверить локальную базу данных",
                    message = "Запись метаданных инициализации не подтверждена.",
                )
            }

            DatabaseStatus.Ready(
                databaseLocationLabel = opened.displayLocation,
                schemaVersion = opened.schemaVersion,
                foreignKeysEnabled = opened.foreignKeysEnabled,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            DatabaseStatus.Error(
                title = "Ошибка инициализации локальной базы данных",
                message = ex.message?.takeIf { it.isNotBlank() } ?: ex::class.simpleName.orEmpty(),
            )
        }
    }

    private companion object {
        const val META_BOOTSTRAP_KEY = "bootstrap_status"
    }
}

