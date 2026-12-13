package app.tandemforactual.ui.feature.retirement

import app.tandemforactual.data.planning.SuperYear

/**
 * What an Australian super card shares with the other one: the year's figures once the accounts' history is in ([year] is
 * null until [load] is loaded), and whether a deduction claim for the year can still be entered.
 */
internal data class SuperCard(
    val year: SuperYear?,
    val load: HistoryLoad,
    val claimable: Boolean,
)
