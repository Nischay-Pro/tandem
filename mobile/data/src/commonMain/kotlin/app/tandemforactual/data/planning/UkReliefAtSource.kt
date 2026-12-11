package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp

/**
 * How an account handles UK relief at source. [GROSS_UP]: a SIPP, where your payments count with their relief added and the
 * relief credit isn't counted again. [BY_PAYMENT_YEAR]: a workplace pension, whose payroll deposits can mix your money and
 * your employer's, so a relief credit counts when it arrives, in the tax year of the payments it's for.
 */
enum class ReliefAtSource { NONE, GROSS_UP, BY_PAYMENT_YEAR }

/**
 * The Actual payees UK pension deposits come from: [relief] for relief-at-source credits, [transfers] for pensions moved in.
 * [reliefStraightAway] is a provider that adds relief with each payment instead of when HMRC pays it.
 */
data class UkPensionPayees(
    val relief: Set<String> = emptySet(),
    val transfers: Set<String> = emptySet(),
    val reliefStraightAway: Boolean = false,
) {
    companion object {
        private fun ukAccounts(profiles: List<RetirementProfile>) =
            profiles.filter { it.planId == Sipp.id || it.planId == UkPension.id }.flatMap { it.accountIds }.toSet()

        /** Payees, by id and name, of the money paid into UK pension accounts from outside the budget. */
        fun depositPayees(
            profiles: List<RetirementProfile>,
            movements: Map<String, List<AccountMovement>>,
        ): Map<String, String> =
            ukAccounts(profiles)
                .flatMap { movements[it].orEmpty() }
                .filter { it.amountMinor > 0 && it.otherAccountId == null }
                .mapNotNull { movement -> movement.payeeId?.let { id -> movement.payee?.let { id to it } } }
                .sortedBy { it.second.lowercase() }
                .toMap()

        /** Tandem's guess at the relief payees, before the person picks them: names with "HMRC" or "tax relief". */
        fun guessRelief(payees: Map<String, String>): Set<String> =
            payees.filterValues { name -> "hmrc" in name.lowercase() || "tax relief" in name.lowercase() }.keys

        /** The one profile whose UK allowance settings hold the relief choices: the workplace pension, else the SIPP. */
        fun settingsProfile(profiles: List<RetirementProfile>): RetirementProfile? =
            profiles.firstOrNull { it.planId == UkPension.id } ?: profiles.firstOrNull { it.planId == Sipp.id }

        /** The payees chosen in the UK allowance settings, or the guessed relief payees until they're chosen. */
        fun of(
            profiles: List<RetirementProfile>,
            movements: Map<String, List<AccountMovement>>,
        ): UkPensionPayees {
            val saved = settingsProfile(profiles)?.ukAllowance
            return UkPensionPayees(
                saved?.reliefPayeeIds?.toSet() ?: guessRelief(depositPayees(profiles, movements)),
                saved?.transferPayeeIds.orEmpty().toSet(),
                saved?.reliefStraightAway == true,
            )
        }
    }
}

/**
 * Counts relief at source in one account. [payments] are your payments into it, oldest first, and [grossed] says which of them
 * count with relief added. [straightAway] is a provider that adds relief with each payment.
 */
internal class ReliefCounter(
    private val plan: RetirementPlan,
    private val relief: ReliefAtSource,
    private val payments: List<AccountMovement>,
    private val straightAway: Boolean,
    private val grossed: (AccountMovement) -> Boolean,
) {
    private var matched = 0L

    /** What a payment of yours counts as. */
    fun payment(movement: AccountMovement): Long =
        if (relief == ReliefAtSource.GROSS_UP && grossed(movement)) UkPension.grossUp(movement.amountMinor) else movement.amountMinor

    /**
     * The plan year a relief credit counts in and how much of it counts. In a SIPP, the part already added to payments made
     * up to [SAME_DAYS] after it isn't counted again.
     */
    fun credit(movement: AccountMovement): Pair<Int, Long> {
        val unmatched =
            if (relief == ReliefAtSource.GROSS_UP) {
                val latest = ActualDates.addDays(movement.date, SAME_DAYS)
                val added = payments.filter { it.date <= latest && grossed(it) }.sumOf { payment(it) - it.amountMinor }
                minOf(movement.amountMinor, (added - matched).coerceAtLeast(0L)).also { matched += it }
            } else {
                0L
            }
        return year(movement.date) to movement.amountMinor - unmatched
    }

    /**
     * With [straightAway], the tax year of the payment it lands on or up to [SAME_DAYS] after. Otherwise, or with no such
     * payment, the one HMRC's claim cycle gives: a claim made in a month covers tax months up to the one ending on the 5th of
     * that month and is paid on the 21st of the next, so a credit on day D covers up to the tax month ending on the 5th of the
     * month before the month of D minus 20 days.
     */
    private fun year(date: String): Int {
        val from = ActualDates.addDays(date, -SAME_DAYS)
        if (straightAway) payments.lastOrNull { it.date in from..date }?.let { return plan.planYear(it.date) }
        val claimed = ActualDates.addDays(date, -CLAIM_TO_PAYMENT_DAYS)
        val year = claimed.take(4).toInt()
        val month = claimed.substring(5, 7).toInt()
        val covered = if (month == 1) "${year - 1}-12-05" else "$year-${(month - 1).toString().padStart(2, '0')}-05"
        return plan.planYear(covered)
    }
}

private const val SAME_DAYS = 3
private const val CLAIM_TO_PAYMENT_DAYS = 20
