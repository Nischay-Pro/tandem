package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** How the simulation's chance that the money lasts reads in words. */
enum class OutlookBand { ON_TRACK, CLOSE, NEEDS_ATTENTION }

/** Saving [extraMonthlyMinor] more each month until retirement brings the chance that the money lasts to about [percent]. */
data class SavingWhatIf(
    val extraMonthlyMinor: Long,
    val percent: Int,
)

/** A yearly salary of [minor] in [currency]. */
data class Salary(
    val minor: Long,
    val currency: String,
)

/** The salary for the savings rate, and the currencies of plan salaries left out because they have no rate to compare. */
data class SalaryLookup(
    val salary: Salary?,
    val missingRates: Set<String>,
)

/** This plan year's money into the linked plans, yours and your employer's, against a yearly [salaryMinor] in [currency]. */
data class SavingsRate(
    val ownMinor: Long,
    val employerMinor: Long,
    val salaryMinor: Long,
    val currency: String,
) {
    val basisPoints: Int get() = ((ownMinor + employerMinor) * 10_000 / salaryMinor).toInt()
}

/** Savings as a multiple of salary at [age], against the rule-of-thumb multiple for that age; both in hundredths. */
data class SavingsMilestone(
    val age: Int,
    val multipleHundredths: Int,
    val targetHundredths: Int,
)

/**
 * The savings rate to aim for, a yearly salary that replaces the plans' own, whether the milestones card is hidden, and the
 * [salaryCurrency] the salary was entered in. Kept only in Tandem's planning records.
 */
data class RetirementTargets(
    val targetSavingsRateBasisPoints: Int = DEFAULT_SAVINGS_RATE_BASIS_POINTS,
    val salaryMinor: Long? = null,
    val hideMilestones: Boolean = false,
    val salaryCurrency: String? = null,
) {
    fun toJson(): JsonObject =
        jsonOf(
            "targetSavingsRateBasisPoints" to JsonPrimitive(targetSavingsRateBasisPoints),
            "salaryMinor" to salaryMinor.json(),
            "hideMilestones" to JsonPrimitive(hideMilestones),
            "salaryCurrency" to salaryCurrency.json(),
        )

    companion object {
        const val TYPE = "planning.retirement_targets"
        const val ID = "targets"

        /** Saving about 15% of pay, your own and your employer's together, is a common rule of thumb. */
        const val DEFAULT_SAVINGS_RATE_BASIS_POINTS = 1_500

        fun fromJson(body: JsonObject): RetirementTargets {
            val salary = body.long("salaryMinor")?.takeIf { it > 0 }
            return RetirementTargets(
                body.int("targetSavingsRateBasisPoints")?.coerceIn(0, 10_000) ?: DEFAULT_SAVINGS_RATE_BASIS_POINTS,
                salary,
                (body["hideMilestones"] as? JsonPrimitive)?.booleanOrNull == true,
                body.text("salaryCurrency")?.takeIf { salary != null },
            )
        }
    }
}

fun PlanningStore.retirementTargets(): Flow<RetirementTargets> =
    observe(RetirementTargets.TYPE).map { list ->
        list.firstOrNull()?.let { RetirementTargets.fromJson(it.second) } ?: RetirementTargets()
    }

suspend fun PlanningStore.saveRetirementTargets(targets: RetirementTargets) =
    put(RetirementTargets.ID, RetirementTargets.TYPE, targets.toJson())

/** Age and salary multiple pairs for the savings milestones: none at 22, then about 1× by 30 up to 10× by 67. */
private val milestones = listOf(22 to 0, 30 to 100, 40 to 300, 50 to 600, 60 to 800, 67 to 1_000)

/** Progress toward retirement at a glance: the outlook in words, the savings rate and savings by age. */
object RetirementProgress {
    /** At or above this chance that the money lasts, the outlook is on track. */
    const val ON_TRACK_PERCENT = 85

    /** At or above this chance, and below [ON_TRACK_PERCENT], the outlook is close; below it, it needs attention. */
    const val CLOSE_PERCENT = 60

    /** Trials for the what-if run; enough for a rough answer, few enough to run quickly. */
    const val WHAT_IF_TRIALS = 500

    fun band(percent: Int): OutlookBand =
        when {
            percent >= ON_TRACK_PERCENT -> OutlookBand.ON_TRACK
            percent >= CLOSE_PERCENT -> OutlookBand.CLOSE
            else -> OutlookBand.NEEDS_ATTENTION
        }

    /** The chance as a whole percent, as shown and banded. */
    fun percent(simulation: RetirementSimulation): Int = (simulation.successRate * 100).roundToInt()

    /** A round monthly amount worth trying: a tenth of monthly spending in retirement, rounded up to a multiple of 50. */
    fun extraMonthlyStep(yearlySpendingMinor: Long): Long = ((yearlySpendingMinor / 120 + 4_999) / 5_000).coerceAtLeast(1) * 5_000

    /**
     * What saving a little more each month would do, from two short runs on the same market paths; the change between them
     * is added to [currentPercent]. Null when saving more doesn't help, such as once retired.
     */
    fun whatIf(
        scenario: RetirementScenario,
        currentPercent: Int,
    ): SavingWhatIf? {
        val monthly = extraMonthlyStep(scenario.yearlySpendingMinor)
        val more = scenario.copy(yearlyContributionMinor = scenario.yearlyContributionMinor + monthly * 12)
        val base = RetirementSimulations.simulate(scenario, WHAT_IF_TRIALS, RetirementSimulations.DEFAULT_SEED).successRate
        val raised = RetirementSimulations.simulate(more, WHAT_IF_TRIALS, RetirementSimulations.DEFAULT_SEED).successRate
        val gain = ((raised - base) * 100).roundToInt()
        return if (gain <= 0 || currentPercent >= 100) null else SavingWhatIf(monthly, (currentPercent + gain).coerceAtMost(100))
    }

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
    ): SalaryLookup {
        targets.salaryMinor?.let { minor ->
            return SalaryLookup(Salary(minor, targetsSalaryCurrency(targets, profiles, budgetCurrency, accountCurrencies)), emptySet())
        }
        val plans = profiles.mapNotNull { profile -> planCurrency(profile, budgetCurrency, accountCurrencies)?.let { profile to it } }
        val salaries = plans.mapNotNull { (profile, currency) -> profile.salaryMinor?.takeIf { it > 0 }?.let { Salary(it, currency) } }
        val reference = salaries.firstOrNull()?.currency ?: return SalaryLookup(null, emptySet())
        val compared = salaries.map { it to inCurrency(it.minor, it.currency, reference, rates) }
        val largest = compared.mapNotNull { (salary, minor) -> minor?.let { salary to it } }.maxBy { it.second }.first
        return SalaryLookup(largest, compared.filter { it.second == null }.map { it.first.currency }.toSet())
    }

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

    /**
     * Money into the linked plans in the plan year [today] falls in, against [salary]; [movements] are in the salary's
     * currency, as [countedMovements] gives them. An account linked to two plans counts once, and EPS and DPSP deposits are
     * the employer's. A SIPP is counted with the workplace pension, as its card shows. [ukRelief] is the saved UK relief
     * setting.
     */
    fun savingsRate(
        profiles: List<RetirementProfile>,
        movements: Map<String, List<AccountMovement>>,
        today: String,
        salary: Salary,
        ukRelief: UkReliefSetting? = null,
    ): SavingsRate {
        val planAccounts = RetirementContributions.linkedPlans(profiles)
        val ukPayees = UkPensionPayees.of(ukRelief, profiles, movements)
        val plans = profiles.mapNotNull { profile -> RetirementPlans.byId(profile.planId)?.let { profile to it } }
        val sipps =
            plans
                .filter { it.second == Sipp }
                .map { it.first }
                .takeIf { plans.any { it.second == UkPension } }
                .orEmpty()
        val counted = mutableSetOf<String>()
        val parts =
            plans
                .filter { (profile, _) -> profile !in sipps }
                .sortedBy { (_, plan) -> plan != UkPension && plan != Sipp }
                .map { (profile, plan) ->
                    val folded = if (plan == UkPension) sipps else emptyList()
                    Triple(profile, plan, (listOf(profile) + folded).flatMap { it.accountIds }.filter(counted::add))
                }.filter { it.third.isNotEmpty() }
                .map { (_, plan, ids) ->
                    val totals = RetirementContributions.acrossAccounts(plan, ids, movements, planAccounts, ukPayees)
                    RetirementRoom.split(plan, totals[plan.planYear(today)] ?: YearMovements())
                }
        return SavingsRate(parts.sumOf { it.first }, parts.sumOf { it.second }, salary.minor, salary.currency)
    }

    /** The rule-of-thumb salary multiple for [age] in hundredths, straight-line between milestones; null at 22 and under. */
    fun milestoneTarget(age: Int): Int? {
        if (age <= milestones.first().first) return null
        val upper = milestones.firstOrNull { it.first >= age } ?: return milestones.last().second
        val lower = milestones.last { it.first < age }
        return lower.second + (upper.second - lower.second) * (age - lower.first) / (upper.first - lower.first)
    }

    /** Savings of [balanceMinor] against a yearly [salaryMinor] at [age]; null without an age or salary, or before 23. */
    fun milestone(
        age: Int?,
        balanceMinor: Long,
        salaryMinor: Long?,
    ): SavingsMilestone? {
        val known = age ?: return null
        val target = milestoneTarget(known) ?: return null
        val salary = salaryMinor?.takeIf { it > 0 } ?: return null
        return SavingsMilestone(known, (balanceMinor.coerceAtLeast(0) * 100 / salary).toInt(), target)
    }
}
