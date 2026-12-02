package com.sonchasapps.ilfa_analitics.data

import com.ilfa.database.JvmDatabaseDriverFactory
import com.ilfa.import.DesktopImportWorkflow
import com.ilfa.import.SqlDelightXlsImportService
import com.ilfa.llm.EmbeddedLlamaTextGenerationClient
import com.ilfa.llm.EmbeddedModelSetup
import com.sonchasapps.ilfa_analitics.data.database.IlfaDatabase
import com.sonchasapps.ilfa_analitics.data.repository.SqlDelightAnalyticsRepositoryImpl
import com.sonchasapps.ilfa_analitics.data.repository.SqlDelightCustomersRepositoryImpl
import com.sonchasapps.ilfa_analitics.data.repository.SqlDelightMarketingRepositoryImpl
import com.sonchasapps.ilfa_analitics.domain.importing.ImportWorkflow
import com.sonchasapps.ilfa_analitics.llm.api.LocalModelSetup
import com.sonchasapps.ilfa_analitics.llm.api.LocalTextGenerationClient
import com.sonchasapps.ilfa_analitics.presentation.analytics.AnalyticsViewModel
import com.sonchasapps.ilfa_analitics.presentation.customers.CustomersViewModel
import com.sonchasapps.ilfa_analitics.presentation.marketing.MarketingViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer private constructor(
    private val driver: app.cash.sqldelight.db.SqlDriver,
    private val llamaClient: EmbeddedLlamaTextGenerationClient,
    val analyticsViewModel: AnalyticsViewModel,
    val customersViewModel: CustomersViewModel,
    val marketingViewModel: MarketingViewModel,
    val importWorkflow: ImportWorkflow,
    val localModelSetup: LocalModelSetup,
    val textGenerationClient: LocalTextGenerationClient,
    val hasImportedData: Boolean,
) {
    fun close() {
        llamaClient.close()
        driver.close()
    }

    companion object {
        fun create(): AppContainer {
            val opened = JvmDatabaseDriverFactory().openOrCreate()
            val db = IlfaDatabase(driver = opened.driver)
            val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val llamaClient = EmbeddedLlamaTextGenerationClient()

            return AppContainer(
                driver = opened.driver,
                llamaClient = llamaClient,
                analyticsViewModel = AnalyticsViewModel(
                    repo = SqlDelightAnalyticsRepositoryImpl(db = db, scope = appScope),
                ),
                customersViewModel = CustomersViewModel(
                    repo = SqlDelightCustomersRepositoryImpl(db = db, scope = appScope),
                ),
                marketingViewModel = MarketingViewModel(
                    repo = SqlDelightMarketingRepositoryImpl(db = db, scope = appScope),
                ),
                importWorkflow = DesktopImportWorkflow(SqlDelightXlsImportService(db)),
                localModelSetup = EmbeddedModelSetup(),
                textGenerationClient = llamaClient,
                hasImportedData = db.patientQueries.countPatients().executeAsOne() > 0L,
            )
        }
    }
}
