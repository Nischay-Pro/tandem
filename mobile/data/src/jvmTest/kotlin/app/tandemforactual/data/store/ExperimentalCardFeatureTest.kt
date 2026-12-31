package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class ExperimentalCardFeatureTest : LocalBudgetRepositoryFixtures() {
    private val settings = BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, "before", false)

    @Test
    fun experimentalCardsHideUntilTheirFeatureIsOnAsInActual() {
        val cards =
            mapOf(
                "budget-analysis-card" to ExperimentalCardFeature.BUDGET_ANALYSIS,
                "balance-forecast-card" to ExperimentalCardFeature.BALANCE_FORECAST,
                "formula-card" to ExperimentalCardFeature.FORMULA,
                "sankey-card" to ExperimentalCardFeature.SANKEY,
                "monte-carlo-card" to ExperimentalCardFeature.MONTE_CARLO,
            )
        cards.forEach { (type, feature) ->
            assertEquals(feature, hiddenExperimentalCard(type, null, ActualRelease.ACTUAL_26_12))
            assertEquals(feature, hiddenExperimentalCard(type, settings, ActualRelease.ACTUAL_26_12))
            assertEquals(feature, hiddenExperimentalCard(type, settings.copy(enabledFlags = setOf("currency")), ActualRelease.ACTUAL_26_12))
            assertNull(hiddenExperimentalCard(type, settings.copy(enabledFlags = setOf(feature.flag)), ActualRelease.ACTUAL_26_12))
        }
        assertEquals(
            listOf("budgetAnalysisReport", "balanceForecastReport", "formulaMode", "sankeyReport", "monteCarloReport"),
            ExperimentalCardFeature.entries.map { it.flag },
        )
        assertNull(hiddenExperimentalCard("net-worth-card", null, ActualRelease.ACTUAL_26_12))
        assertNull(hiddenExperimentalCard("calendar-card", settings, ActualRelease.ACTUAL_26_12))
        assertTrue(ExperimentalCardFeature.FORMULA.isOn(settings.copy(enabledFlags = setOf("formulaMode"))))
        assertFalse(ExperimentalCardFeature.FORMULA.isOn(settings.copy(enabledFlags = setOf("sankeyReport"))))
        assertFalse(ExperimentalCardFeature.FORMULA.isOn(null))
    }

    @Test
    fun sankeyAndMonteCarloCardsNeedNoFeatureFrom271() {
        val flagged = listOf("sankey-card", "monte-carlo-card")
        for (release in ActualRelease.entries) {
            val needed = release != ActualRelease.ACTUAL_27_1
            flagged.forEach { assertEquals(needed, hiddenExperimentalCard(it, settings, release) != null, "$it on $release") }
            listOf("budget-analysis-card", "balance-forecast-card", "formula-card").forEach {
                assertTrue(hiddenExperimentalCard(it, settings, release) != null, "$it on $release")
            }
        }
    }

    @Test
    fun enabledFeaturesAreKeptWithTheDisplaySettingsAndFollowEachSync() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                assertNull(repository.observeBudgetDisplaySettings(BUDGET).first())
                val on = settings.copy(enabledFlags = setOf("formulaMode", "sankeyReport"))
                repository.storeBudgetDisplaySettings(BUDGET, GENERATION, on)
                assertEquals(on, repository.readBudgetDisplaySettings(BUDGET))
                assertEquals(on, repository.observeBudgetDisplaySettings(BUDGET).first())
                repository.storeBudgetDisplaySettings(BUDGET, GENERATION, settings)
                assertEquals(emptySet(), repository.observeBudgetDisplaySettings(BUDGET).first()?.enabledFlags)
            } finally {
                database.close()
            }
        }

    @Test
    fun settingsSavedWithoutFeaturesReadAsAllOff() =
        runBlocking {
            val database = newDatabase()
            try {
                val body =
                    """{"currencyCode":"USD","currencySymbol":"$","currencyFractionDigits":2,"numberFormat":null,""" +
                        """"hideFraction":false,"currencySymbolPosition":"before","currencySpaceBetweenAmountAndSymbol":false}"""
                database.budgetRecordDao().put(
                    BudgetRecordEntity(
                        budgetId = BUDGET,
                        recordType = "budget-settings",
                        recordId = "display",
                        remoteJson = body,
                        remoteRevision = null,
                        localJson = null,
                        localDeleted = false,
                        remoteDeleted = false,
                        syncGeneration = GENERATION,
                        recordDate = null,
                        accountId = null,
                        categoryId = null,
                        payeeId = null,
                        amountMinor = null,
                        budgetMonth = null,
                    ),
                )
                assertEquals(emptySet(), LocalBudgetRepository(database) { 100L }.readBudgetDisplaySettings(BUDGET)?.enabledFlags)
            } finally {
                database.close()
            }
        }
}
