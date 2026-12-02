package com.ilfa.database

import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

object DatabaseBackup {
    fun create(databaseFile: Path, backupDirectory: Path): Path {
        require(Files.isRegularFile(databaseFile)) { "База данных не найдена" }
        Files.createDirectories(backupDirectory)
        val backup = backupDirectory.resolve(
            "ilfa-" + java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".db",
        )
        FileChannel.open(databaseFile, StandardOpenOption.READ).use { source ->
            source.transferTo(0, source.size(), FileChannel.open(
                backup,
                StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE,
            ))
        }
        return backup
    }

    fun copyForExport(databaseFile: Path, destination: Path) {
        Files.copy(databaseFile, destination, StandardCopyOption.REPLACE_EXISTING)
    }
}
