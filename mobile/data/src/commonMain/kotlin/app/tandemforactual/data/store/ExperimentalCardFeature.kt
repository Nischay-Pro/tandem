package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualRelease

/**
 * A dashboard card that Actual shows only while one of its experimental features is on, with the feature's flag name.
 * While it is off Actual leaves the card empty and can't add new ones. A [reportCard] needs none where the release builds it in.
 */
enum class ExperimentalCardFeature(
    internal val type: String,
    val flag: String,
    private val reportCard: Boolean = false,
) {
    BUDGET_ANALYSIS("budget-analysis-card", "budgetAnalysisReport"),
    BALANCE_FORECAST(BALANCE_FORECAST_CARD, "balanceForecastReport"),
    FORMULA(FORMULA_CARD, "formulaMode"),
    SANKEY("sankey-card", "sankeyReport", reportCard = true),
    MONTE_CARLO(MONTE_CARLO_CARD, "monteCarloReport", reportCard = true),
    ;

    /** Whether the budget's Actual settings have this feature on. */
    fun isOn(settings: BudgetDisplaySettings?): Boolean = settings?.enabledFlags.orEmpty().contains(flag)

    internal fun hides(
        settings: BudgetDisplaySettings?,
        release: ActualRelease,
    ): Boolean = !isOn(settings) && !(reportCard && release.builtInReportCards)
}

/** The experimental feature a card of Actual's [type] is waiting for on [release], or null when Actual shows the card. */
fun hiddenExperimentalCard(
    type: String,
    settings: BudgetDisplaySettings?,
    release: ActualRelease,
): ExperimentalCardFeature? = ExperimentalCardFeature.entries.firstOrNull { it.type == type }?.takeIf { it.hides(settings, release) }
