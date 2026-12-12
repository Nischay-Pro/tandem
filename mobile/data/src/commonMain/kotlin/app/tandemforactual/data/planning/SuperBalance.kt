package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper

/** A total super balance on the 30 June before a financial year, and whether it was entered by hand. */
data class SuperBalance(
    val minor: Long,
    val entered: Boolean,
) {
    companion object {
        /** Whether [planId] is an Australian super plan, whose caps depend on the total super balance. */
        fun isSuper(planId: String): Boolean = planId == AuSuper.id || planId == AuSuperNonConcessional.id

        /** The date at the end of which the balance for financial [year] is taken: the 30 June before it starts. */
        fun dateFor(year: Int): String = "$year-06-30"

        /** The total super balance entered for financial [year] in any super plan, or null. */
        fun entered(
            year: Int,
            profiles: List<RetirementProfile>,
        ): SuperBalance? =
            profiles
                .filter { isSuper(it.planId) }
                .firstNotNullOfOrNull { it.superBalance?.takeIf { entered -> entered.year == year } }
                ?.let { SuperBalance(it.amountMinor, entered = true) }

        /**
         * The total super balance for financial [year]: the one [entered] for it, else the balance of every account linked to
         * a super plan at the end of [dateFor]. [startDates] is each account's first entry, its starting balance included.
         * Null when none is entered and that balance can't be found.
         */
        fun forYear(
            year: Int,
            profiles: List<RetirementProfile>,
            balances: Map<String, Long?>,
            movements: Map<String, List<AccountMovement>>,
            startDates: Map<String, String>,
            rates: ConversionRates,
        ): SuperBalance? {
            entered(year, profiles)?.let { return it }
            val ids = profiles.filter { isSuper(it.planId) }.flatMap { it.accountIds }.distinct()
            if (ids.isEmpty()) return null
            val date = dateFor(year)
            val each =
                ids.map { id ->
                    val known = startDates[id]?.let { it <= date } == true
                    if (known) balanceOn(date, balances[id], movements[id].orEmpty(), rates.accountCurrencies[id], rates.rates) else null
                }
            return if (each.any { it == null }) null else SuperBalance(each.sumOf { it!! }, entered = false)
        }

        /**
         * An account's balance in Australian dollars at the end of [date], from its balance today less what moved after. Null
         * when today's balance isn't known or its currency has no rate.
         */
        internal fun balanceOn(
            date: String,
            todayMinor: Long?,
            movements: List<AccountMovement>,
            currency: String?,
            rates: List<ExchangeRate>,
        ): Long? {
            val today = todayMinor ?: return null
            val then = today - movements.filter { it.date > date }.sumOf { it.amountMinor }
            if (currency == null || currency == AuSuper.currency) return then
            return rateBetween(currency, AuSuper.currency, rates, date)?.let { convertMinor(then, it) }
        }
    }
}

/** Each account's currency, for those that have one set, and the exchange rates entered. */
data class ConversionRates(
    val accountCurrencies: Map<String, String>,
    val rates: List<ExchangeRate>,
)

/**
 * An Australian financial year's figures that every super card shares: the total super balance before it ([balance], null
 * when it can't be found), your personal contributions across every account linked to a super plan, and the deduction you
 * claim for them, if entered.
 */
data class SuperYear(
    val balance: SuperBalance?,
    val personalMinor: Long,
    val claimMinor: Long?,
) {
    /** The claim, up to what you paid in yourself: the part of your personal contributions that is concessional. */
    val claimedMinor: Long get() = (claimMinor ?: 0L).coerceIn(0L, personalMinor.coerceAtLeast(0L))

    /** Your personal contributions that stay non-concessional. */
    val nonConcessionalMinor: Long get() = (personalMinor - claimedMinor).coerceAtLeast(0L)

    companion object {
        /** The deduction claimed for financial [year] in any super plan, or null when none is entered. */
        fun claim(
            year: Int,
            profiles: List<RetirementProfile>,
        ): Long? = profiles.filter { SuperBalance.isSuper(it.planId) }.firstNotNullOfOrNull { it.deductionClaims[year] }

        /**
         * Your personal contributions in financial [year] across every account linked to a super plan, each counted once, from
         * [movements] in Australian dollars. Moves between super accounts are rollovers, not contributions.
         */
        fun personal(
            year: Int,
            profiles: List<RetirementProfile>,
            movements: Map<String, List<AccountMovement>>,
        ): Long {
            val ids = profiles.filter { SuperBalance.isSuper(it.planId) }.flatMap { it.accountIds }.distinct()
            val planAccounts = RetirementContributions.linkedPlans(profiles)
            val totals = RetirementContributions.acrossAccounts(AuSuperNonConcessional, ids, movements, planAccounts, UkPensionPayees())
            return totals[year]?.ownMinor ?: 0L
        }
    }
}
