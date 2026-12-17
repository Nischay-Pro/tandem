package app.tandemforactual.ui.feature.reports

/** A month's counted income and spending. */
internal data class MonthlyIncomeSpendingAggregate(
    val monthId: String,
    val incomeMinor: Long,
    val spendingMinor: Long,
)
