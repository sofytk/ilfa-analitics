package com.sonchasapps.ilfa_analitics

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.sonchasapps.ilfa_analitics.data.AppContainer

fun main() = application {
    val container = AppContainer.create()

    Window(
        onCloseRequest = {
            container.close()
            exitApplication()
        },
        title = "Ilfa Analytics",
        state = rememberWindowState(size = DpSize(1512.dp, 982.dp)),
    ) {
        App(
            analyticsVm = container.analyticsViewModel,
            customersVm = container.customersViewModel,
            marketingVm = container.marketingViewModel,
            importWorkflow = container.importWorkflow,
            localModelSetup = container.localModelSetup,
            textGenerationClient = container.textGenerationClient,
            hasImportedData = container.hasImportedData,
        )
    }
}