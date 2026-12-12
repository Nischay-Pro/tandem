package app.tandemforactual.data.regions.nl.retirement.lijfrente

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.AnnualLimit
import app.tandemforactual.data.regions.global.retirement.RetirementPlan

/**
 * Lijfrente or bank savings for retirement, deductible up to your jaarruimte. The limit here is the highest jaarruimte
 * anyone can have; your own is usually lower, and unused room from earlier years (reserveringsruimte) can add to it.
 */
object Lijfrente : RetirementPlan() {
    override val id = "nl-lijfrente"
    override val displayName = "Lijfrente (jaarruimte)"
    override val region = Region.NL
    override val currency = "EUR"
    override val isPension = true
    override val accountKeywords = listOf("Lijfrente", "Jaarruimte", "Banksparen")
    override val source =
        "Belastingdienst Overzicht cijfers leven 2026; " +
            "Bijstellingsregeling directe belastingen 2026, Stcrt. 2025, 40487 (belastingdienst.nl)"

    override val limits =
        listOf(
            AnnualLimit(2023, 3_455_000),
            AnnualLimit(2024, 3_607_700),
            AnnualLimit(2025, 3_579_800),
            AnnualLimit(2026, 3_558_900),
        )
}
