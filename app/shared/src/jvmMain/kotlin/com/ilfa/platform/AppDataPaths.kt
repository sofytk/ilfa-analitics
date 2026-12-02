package com.ilfa.platform

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

object AppDataPaths {
    private const val APP_DIR_NAME = "IlfaDentalIntelligence"
    private const val DB_FILE_NAME = "ilfa.db"

    fun resolveAppDataDirectory(
        osName: String = System.getProperty("os.name").orEmpty(),
        userHome: String = System.getProperty("user.home").orEmpty(),
        appDataEnv: String? = System.getenv("APPDATA"),
        xdgDataHomeEnv: String? = System.getenv("XDG_DATA_HOME"),
    ): Path {
        val normalizedOs = osName.lowercase()
        val baseDir = when {
            normalizedOs.contains("mac") || normalizedOs.contains("darwin") ->
                Paths.get(userHome, "Library", "Application Support")
            normalizedOs.contains("win") ->
                appDataEnv?.takeIf { it.isNotBlank() }?.let { Paths.get(it) }
                    ?: Paths.get(userHome, "AppData", "Roaming")
            else ->
                xdgDataHomeEnv?.takeIf { it.isNotBlank() }?.let { Paths.get(it) }
                    ?: Paths.get(userHome, ".local", "share")
        }
        return baseDir.resolve(APP_DIR_NAME)
    }

    fun resolveDatabaseFile(): Path {
        val dir = resolveAppDataDirectory()
        Files.createDirectories(dir)
        return dir.resolve(DB_FILE_NAME)
    }
}

