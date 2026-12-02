package com.ilfa.import

import com.sonchasapps.ilfa_analitics.domain.importing.ImportPreviewStep
import com.sonchasapps.ilfa_analitics.domain.importing.ImportProgress
import com.sonchasapps.ilfa_analitics.domain.importing.ImportWorkflow
import kotlinx.coroutines.flow.Flow
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

class DesktopImportWorkflow(
    private val service: SqlDelightXlsImportService,
) : ImportWorkflow {
    override suspend fun chooseFiles(): List<String> {
        val chooser = JFileChooser().apply {
            dialogTitle = "Выберите папку или файлы визитов"
            fileSelectionMode = JFileChooser.FILES_AND_DIRECTORIES
            isMultiSelectionEnabled = true
            fileFilter = FileNameExtensionFilter("Файлы визитов Excel (*.xls)", "xls")
        }
        if (chooser.showOpenDialog(null) != JFileChooser.APPROVE_OPTION) return emptyList()
        return (chooser.selectedFiles.toList().ifEmpty { listOfNotNull(chooser.selectedFile) })
            .map(File::getAbsolutePath)
    }

    override fun preview(paths: List<String>): Flow<ImportPreviewStep> =
        service.preview(paths.map(::File))

    override fun commit(paths: List<String>): Flow<ImportProgress> =
        service.commit(paths.map(::File))
}
