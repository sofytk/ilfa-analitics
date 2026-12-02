package com.ilfa.database

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ilfa.platform.AppDataPaths
import com.sonchasapps.ilfa_analitics.data.database.DatabaseDriverFactory
import com.sonchasapps.ilfa_analitics.data.database.IlfaDatabase
import com.sonchasapps.ilfa_analitics.data.database.OpenedDriver
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

class JvmDatabaseDriverFactory(
    private val databasePathProvider: () -> Path = AppDataPaths::resolveDatabaseFile,
) : DatabaseDriverFactory {

    override fun openOrCreate(): OpenedDriver {
        val dbPath = databasePathProvider().toAbsolutePath().normalize()
        dbPath.parent?.let { Files.createDirectories(it) }

        val properties = Properties().apply {
            put("foreign_keys", "true")
        }
        val driver = JdbcSqliteDriver("jdbc:sqlite:$dbPath", properties)
        return try {
            driver.execute(null, "PRAGMA foreign_keys = ON;", 0)
            val foreignKeysOn = readSingleLongPragma(driver, "PRAGMA foreign_keys;") == 1L

            val currentVersion = readSingleLongPragma(driver, "PRAGMA user_version;")
            val targetVersion = IlfaDatabase.Schema.version

            if (currentVersion == 0L) {
                IlfaDatabase.Schema.create(driver)
                driver.execute(null, "PRAGMA user_version = $targetVersion;", 0)
            } else if (currentVersion < targetVersion) {
                IlfaDatabase.Schema.migrate(driver, currentVersion, targetVersion)
                driver.execute(null, "PRAGMA user_version = $targetVersion;", 0)
            }
            ensureStrategyColumns(driver)

            OpenedDriver(
                driver = driver,
                displayLocation = dbPath.toString(),
                foreignKeysEnabled = foreignKeysOn,
                schemaVersion = readSingleLongPragma(driver, "PRAGMA user_version;"),
            )
        } catch (t: Throwable) {
            driver.close()
            throw t
        }
    }

    override fun currentEpochMillis(): Long = System.currentTimeMillis()

    // Non-destructive guard for databases created before Marketing strategy metadata columns were added.
    private fun ensureStrategyColumns(driver: JdbcSqliteDriver) {
        val existing = driver.executeQuery(
            identifier = null,
            sql = "PRAGMA table_info(strategy);",
            mapper = { cursor ->
                val cols = mutableSetOf<String>()
                while (cursor.next().value) {
                    cursor.getString(1)?.let { cols += it }
                }
                QueryResult.Value(cols)
            },
            parameters = 0,
        ).value
        if (existing.isEmpty()) return
        val additions = listOf(
            "strategy_key" to "ALTER TABLE strategy ADD COLUMN strategy_key TEXT;",
            "subtitle" to "ALTER TABLE strategy ADD COLUMN subtitle TEXT NOT NULL DEFAULT '';",
            "is_custom" to "ALTER TABLE strategy ADD COLUMN is_custom INTEGER NOT NULL DEFAULT 0;",
            "service_keyword" to "ALTER TABLE strategy ADD COLUMN service_keyword TEXT;",
            "min_visits" to "ALTER TABLE strategy ADD COLUMN min_visits INTEGER NOT NULL DEFAULT 1;",
            "min_recency_days" to "ALTER TABLE strategy ADD COLUMN min_recency_days INTEGER NOT NULL DEFAULT 0;",
        )
        additions.forEach { (col, ddl) ->
            if (col !in existing) driver.execute(null, ddl, 0)
        }
    }

    private fun readSingleLongPragma(driver: JdbcSqliteDriver, sql: String): Long =
        driver.executeQuery(
            identifier = null,
            sql = sql,
            mapper = { cursor ->
                val value = if (cursor.next().value) cursor.getLong(0) ?: 0L else 0L
                QueryResult.Value(value)
            },
            parameters = 0,
        ).value
}
