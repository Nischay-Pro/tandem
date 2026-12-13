package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.global.retirement.RetirementPlans

/** The salary and linked-account money behind the savings rate and milestones, each in the one currency it's shown in. */
object RetirementCurrencies {
    /** The currency a new salary entered with the targets is typed in: the one all plans share, else the budget's. */
    fun targetsCurrency(
        profiles: List<RetirementProfile>,
        budgetCurrency: String,
        accountCurrencies: Map<String, String>,
    ): String = profiles.mapNotNull { planCurrency(it, budgetCurrency, accountCurrencies) }.distinct().singleOrNull() ?: budgetCurrency

    /** The currency the targets' salary is shown and edited in: the one it was saved in, else [targetsCurrency]. */
    fun targetsSalaryCurrency(
        targets: RetirementTargets,
        profiles: List<RetirementProfile>,
        budgetCurrency: String,
        accountCurrencies: Map<String, String>,
    ): String = targets.salaryCurrency ?: targetsCurrency(profiles, budgetCurrency, accountCurrencies)

    /**
     * The salary the savings rate is worked out against, in the currency the rate is shown in. A salary entered with the
     * targets stays in [targetsSalaryCurrency], and plans in other currencies are converted into it. Otherwise it's the
     * largest salary entered for a plan, in that plan's currency: salaries in other currencies are compared at the latest rate
     * into the first salaried plan's, and one without a rate is left out and named. Neither needs a rate when every plan
     * shares a currency.
     */
    fun salary(
        profiles: List<RetirementProfile>,
        targets: RetirementTargets,
        budgetCurrency: String,
        accountCurrencies: Map<String, String>,
        rates: List<ExchangeRate>,
    ): SalaryLookup =
        targets.salaryMinor?.let { minor ->
            SalaryLookup(Salary(minor, targetsSalaryCurrency(targets, profiles, budgetCurrency, accountCurrencies)), emptySet())
        } ?: largestPlanSalary(profiles, budgetCurrency, accountCurrencies, rates)

    /** [salary] in [currency] at the latest rate; null without one. */
    fun salaryIn(
        salary: Salary,
        currency: String,
        rates: List<ExchangeRate>,
    ): Long? = inCurrency(salary.minor, salary.currency, currency, rates)

    /** The salary entered with the targets, converted into [currency] when it's kept in another; null without one or a rate. */
    fun targetsSalaryIn(
        currency: String,
        profiles: List<RetirementProfile>,
        targets: RetirementTargets,
        budgetCurrency: String,
        accountCurrencies: Map<String, String>,
        rates: List<ExchangeRate>,
    ): Salary? {
        val minor = targets.salaryMinor ?: return null
        val entered = Salary(minor, targetsSalaryCurrency(targets, profiles, budgetCurrency, accountCurrencies))
        return salaryIn(entered, currency, rates)?.let { Salary(it, currency) }
    }

    /**
     * The linked accounts' movements in [currency], the savings rate's. An account without a currency set in
     * [accountCurrencies] is in its plan's, or the budget's for a plan without one, so plans in [currency] need no rate. An
     * account in another currency is converted, or left out and named when there is no rate.
     */
    fun countedMovements(
        profiles: List<RetirementProfile>,
        movements: Map<String, List<AccountMovement>>,
        currency: String,
        budgetCurrency: String,
        accountCurrencies: Map<String, String>,
        rates: List<ExchangeRate>,
    ): ConvertedMovements {
        val linked = linkedCurrencies(profiles, budgetCurrency, accountCurrencies)
        return movementsIn(currency, movements.filterKeys(linked::containsKey), linked, rates)
    }

    /**
     * The linked accounts' [balances] in [currency], for savings by age. Each account is in its own currency, else as in
     * [countedMovements]; one in a currency without a rate is left out and named.
     */
    fun balanceIn(
        currency: String,
        profiles: List<RetirementProfile>,
        balances: Map<String, Long>,
        budgetCurrency: String,
        accountCurrencies: Map<String, String>,
        rates: List<ExchangeRate>,
    ): ConvertedTotal {
        val linked = linkedCurrencies(profiles, budgetCurrency, accountCurrencies)
        return convertedTotal(linked.mapNotNull { (id, from) -> balances[id]?.let { it to from } }, currency, rates)
    }
}

/** The largest salary entered for a plan, compared at the latest rate into the first salaried plan's currency. */
private fun largestPlanSalary(
    profiles: List<RetirementProfile>,
    budgetCurrency: String,
    accountCurrencies: Map<String, String>,
    rates: List<ExchangeRate>,
): SalaryLookup {
    val plans = profiles.mapNotNull { profile -> planCurrency(profile, budgetCurrency, accountCurrencies)?.let { profile to it } }
    val salaries = plans.mapNotNull { (profile, currency) -> profile.salaryMinor?.takeIf { it > 0 }?.let { Salary(it, currency) } }
    val reference = salaries.firstOrNull()?.currency ?: return SalaryLookup(null, emptySet())
    val compared = salaries.map { it to inCurrency(it.minor, it.currency, reference, rates) }
    val largest = compared.mapNotNull { (salary, minor) -> minor?.let { salary to it } }.maxBy { it.second }.first
    return SalaryLookup(largest, compared.filter { it.second == null }.map { it.first.currency }.toSet())
}

private fun inCurrency(
    minor: Long,
    from: String,
    to: String,
    rates: List<ExchangeRate>,
): Long? = if (from == to) minor else rateBetween(from, to, rates)?.let { convertMinor(minor, it) }

/** The currency [profile]'s plan is in: its own, or the first linked account's or the budget's for a plan without one. */
private fun planCurrency(
    profile: RetirementProfile,
    budgetCurrency: String,
    accountCurrencies: Map<String, String>,
): String? = RetirementPlans.byId(profile.planId)?.currencyIn(accountCurrencies[profile.accountIds.firstOrNull()] ?: budgetCurrency)

/** Each linked account's currency: its own when set, else the budget's for a plan without one, or its plan's. */
private fun linkedCurrencies(
    profiles: List<RetirementProfile>,
    budgetCurrency: String,
    accountCurrencies: Map<String, String>,
): Map<String, String> =
    profiles
        .flatMap { profile ->
            val plan = RetirementPlans.byId(profile.planId) ?: return@flatMap emptyList()
            plan.accountCurrencies(profile.accountIds, budgetCurrency, accountCurrencies).toList()
        }.toMap()
