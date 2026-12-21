package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.core.format.reportMonthLabel

/** The month-start period whose spending goes with the selected budget month on [today]. */
internal fun AppState.selectedSpendingPeriod(today: String): String = monthStart.spendingPeriodOf(selectedMonthId, today)

/** [selectedSpendingPeriod]'s name; a period is named after the month it starts in. */
internal fun AppState.selectedSpendingPeriodLabel(today: String): String = reportMonthLabel(selectedSpendingPeriod(today))
