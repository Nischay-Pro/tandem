package app.tandemforactual.data.store

/**
 * A dashboard card that Actual shows only while one of its experimental features is on, with the feature's flag name.
 * While it is off Actual leaves the card empty and can't add new ones.
 */
enum class ExperimentalCardFeature(
    internal val type: String,
    val flag: String,
) {
    BUDGET_ANALYSIS("budget-analysis-card", "budgetAnalysisReport"),
    BALANCE_FORECAST("balance-forecast-card", "balanceForecastReport"),
    FORMULA(FORMULA_CARD, "formulaMode"),
    SANKEY("sankey-card", "sankeyReport"),
    MONTE_CARLO(MONTE_CARLO_CARD, "monteCarloReport"),
    ;

    /** Whether the budget's Actual settings have this feature on. */
    fun isOn(settings: BudgetDisplaySettings?): Boolean = settings?.enabledFlags.orEmpty().contains(flag)
}

/** The experimental feature a card of Actual's [type] is waiting for, or null when Actual shows the card. */
fun hiddenExperimentalCard(
    type: String,
    settings: BudgetDisplaySettings?,
): ExperimentalCardFeature? = ExperimentalCardFeature.entries.firstOrNull { it.type == type }?.takeUnless { it.isOn(settings) }
