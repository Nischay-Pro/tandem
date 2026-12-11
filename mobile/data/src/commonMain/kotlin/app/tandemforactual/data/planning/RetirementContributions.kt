package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import app.tandemforactual.data.regions.us.retirement.hsa.Hsa

/** One transaction in a retirement account. [otherAccountId] is the account on the other side of a transfer. */
data class AccountMovement(
    val date: String,
    val amountMinor: Long,
    val payee: String? = null,
    val notes: String? = null,
    val otherAccountId: String? = null,
)

/**
 * What a movement in a retirement account is, for counting only the money that uses up contribution room. [RELIEF] is the
 * basic-rate relief a UK provider claims from HMRC for relief at source.
 */
enum class MovementKind { OWN, EMPLOYER, GROWTH, ROLLOVER, WITHDRAWAL, RELIEF }

/**
 * How an account handles UK relief at source. [GROSS_UP]: a SIPP, where your payments count with their relief added and the
 * later relief credit isn't counted again. [BY_PAYMENT_YEAR]: a workplace pension, whose payroll deposits can mix your money
 * and your employer's, so a relief credit counts when it arrives, in the tax year of the payment it's for.
 */
enum class ReliefAtSource { NONE, GROSS_UP, BY_PAYMENT_YEAR }

/** One plan year's money in and out of a retirement account, split by where it came from. */
data class YearMovements(
    val ownMinor: Long = 0,
    val employerMinor: Long = 0,
    val growthMinor: Long = 0,
    val rolloverMinor: Long = 0,
    val withdrawnMinor: Long = 0,
)

/**
 * Sorts a retirement account's transactions into your own contributions, employer money, investment growth, rollovers
 * between your own plans, and withdrawals. Whole words in payees and notes name the employer, growth and withdrawal entries;
 * anything else that goes in counts as yours.
 */
object RetirementContributions {
    private val growthWords =
        words(
            "dividends?",
            "interest",
            "capital gains?",
            "distributions?",
            "reinvest(?:s|ed|ing|ment|ments)?",
            "gains?",
            "market",
            "valuation",
            "revaluation",
            "fees?",
            "reconciliation",
            "government bonus",
            "lisa bonus",
            "lifetime isa bonus",
            "hmrc bonus",
        )
    private val employerWords =
        words(
            "employers?",
            "match(?:es|ed|ing)?",
            "company contributions?",
            "profit sharing",
            "safe harbou?r",
            "non-?elective",
            "salary sacrifice",
            "super guarantee",
            "superannuation guarantee",
        )
    private val reliefWords =
        words("hmrc", "tax relief", "basic[ -]rate (?:tax )?relief", "tax reclaim(?:ed)?", "government top[ -]?ups?")
    private val notReliefWords =
        words("(?:no|not|without|excluding) (?:hmrc |government |basic[ -]rate |tax )*(?:relief|reclaim|top[ -]?ups?)")
    private val pensionTransferWords =
        words("pension transfers?", "transfers? in", "transferred in", "transfer values?", "scheme transfers?", "rollovers?", "rolled over")
    private val withdrawalWords = words("withdraw(?:s|n|al|als)?(?! fees?\\b)", "redemptions?", "payouts?")

    /** Plans that only take tax-free transfers from the same plan; money moved in from another plan uses their room. */
    private val ownTransfersOnly = setOf(Tfsa.id, Fhsa.id, Hsa.id)

    private const val RELIEF_LAG_DAYS = 44
    private const val RELIEF_LOOKBACK_DAYS = 183
    private const val RELIEF_TOLERANCE_MINOR = 100

    private fun words(vararg forms: String) = Regex("\\b(?:" + forms.joinToString("|") + ")\\b")

    /** How [plan] treats relief at source in an account linked to [accountPlans]. */
    fun reliefAtSource(
        plan: RetirementPlan,
        accountPlans: Set<String>,
    ): ReliefAtSource =
        when {
            plan == Sipp && Sipp.id in accountPlans -> ReliefAtSource.GROSS_UP
            plan != UkPension -> ReliefAtSource.NONE
            UkPension.id in accountPlans -> ReliefAtSource.BY_PAYMENT_YEAR
            Sipp.id in accountPlans -> ReliefAtSource.GROSS_UP
            else -> ReliefAtSource.NONE
        }

    /** Whether moving money from plan [from] to plan [to] is a tax-free transfer that uses no room. */
    fun isRollover(
        from: String,
        to: String,
    ): Boolean =
        when {
            from == to -> true
            from == Fhsa.id -> to == Rrsp.id || to == GroupRrsp.id
            else -> from !in ownTransfersOnly && to !in ownTransfersOnly
        }

    /** The plans each linked account holds, by account id. */
    fun linkedPlans(profiles: List<RetirementProfile>): Map<String, Set<String>> =
        profiles
            .flatMap { profile -> profile.accountIds.map { it to profile.planId } }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.toSet() }

    /**
     * Yearly totals across [accountIds], each read with [byPlanYear]. A move between two accounts linked to the same plan is a
     * rollover out of one and into the other, so it adds nothing and uses no room.
     */
    fun acrossAccounts(
        plan: RetirementPlan,
        accountIds: Collection<String>,
        movements: Map<String, List<AccountMovement>>,
        planAccounts: Map<String, Set<String>>,
    ): Map<Int, YearMovements> =
        RetirementRoom.merge(
            accountIds.distinct().map { id ->
                byPlanYear(plan, movements[id].orEmpty(), planAccounts - id, reliefAtSource(plan, planAccounts[id].orEmpty()))
            },
        )

    private fun text(movement: AccountMovement) = listOfNotNull(movement.payee, movement.notes).joinToString(" ").lowercase()

    /**
     * [planAccounts] are the other linked accounts and their plans, from [linkedPlans]. In a UK pension, with [ukPension], a
     * deposit from outside the budget that names a pension transfer is a rollover, and one that names HMRC or tax relief, but
     * not right after "no", "not", "without" or "excluding", is a relief credit.
     */
    fun kind(
        movement: AccountMovement,
        plan: RetirementPlan,
        planAccounts: Map<String, Set<String>>,
        ukPension: Boolean = false,
    ): MovementKind {
        val text = text(movement)
        val otherPlans = movement.otherAccountId?.let(planAccounts::get)
        val outgoing = movement.amountMinor < 0
        return when {
            otherPlans != null -> transferKind(plan.id, otherPlans, outgoing)
            movement.otherAccountId == null && outgoing && withdrawalWords.containsMatchIn(text) -> MovementKind.WITHDRAWAL
            movement.otherAccountId == null && growthWords.containsMatchIn(text) -> MovementKind.GROWTH
            outgoing -> MovementKind.WITHDRAWAL
            movement.otherAccountId != null -> MovementKind.OWN
            ukPension && pensionTransferWords.containsMatchIn(text) -> MovementKind.ROLLOVER
            employerWords.containsMatchIn(text) -> MovementKind.EMPLOYER
            ukPension && reliefWords.containsMatchIn(text) && !notReliefWords.containsMatchIn(text) -> MovementKind.RELIEF
            else -> MovementKind.OWN
        }
    }

    /**
     * A relief credit is no more than a quarter of what you paid in over the [RELIEF_LOOKBACK_DAYS] before it, give or take a
     * pound. HMRC pays a provider's claim on the 21st of the month after the claim, made once a tax month (6th to 5th) is over,
     * so relief arrives at least [RELIEF_LAG_DAYS] after the payment, and one claim never spans two tax years.
     */
    private fun plausibleRelief(
        relief: AccountMovement,
        paid: List<AccountMovement>,
    ): Boolean {
        val from = ActualDates.addDays(relief.date, -RELIEF_LOOKBACK_DAYS)
        return relief.amountMinor <= paid.filter { it.date >= from }.sumOf { it.amountMinor } / 4 + RELIEF_TOLERANCE_MINOR
    }

    /** The plan year of the last payment made at least [RELIEF_LAG_DAYS] before [relief], or of [relief] without one. */
    private fun reliefYear(
        plan: RetirementPlan,
        relief: AccountMovement,
        paid: List<AccountMovement>,
    ): Int {
        val latest = ActualDates.addDays(relief.date, -RELIEF_LAG_DAYS)
        return plan.planYear(paid.lastOrNull { it.date <= latest }?.date ?: relief.date)
    }

    private fun transferKind(
        planId: String,
        otherPlans: Set<String>,
        outgoing: Boolean,
    ): MovementKind {
        val rollover = otherPlans.any { other -> if (outgoing) isRollover(planId, other) else isRollover(other, planId) }
        return when {
            rollover -> MovementKind.ROLLOVER
            outgoing -> MovementKind.WITHDRAWAL
            else -> MovementKind.OWN
        }
    }

    /**
     * Totals by [plan]'s years, so an April-to-March plan sums its own financial year. [planAccounts] are the other accounts
     * linked to a plan, whose transfers in are rollovers or new contributions depending on the two plans. [relief] is how the
     * account handles UK relief at source.
     */
    fun byPlanYear(
        plan: RetirementPlan,
        movements: List<AccountMovement>,
        planAccounts: Map<String, Set<String>>,
        relief: ReliefAtSource = ReliefAtSource.NONE,
    ): Map<Int, YearMovements> {
        val totals = mutableMapOf<Int, YearMovements>()
        val paid = mutableListOf<AccountMovement>()
        movements.sortedBy { it.date }.forEach { movement ->
            val amount = movement.amountMinor
            val read = kind(movement, plan, planAccounts, relief != ReliefAtSource.NONE)
            val kind = if (read == MovementKind.RELIEF && !plausibleRelief(movement, paid)) MovementKind.OWN else read
            val year = if (kind == MovementKind.RELIEF) reliefYear(plan, movement, paid) else plan.planYear(movement.date)
            val fromPlan = movement.otherAccountId?.let(planAccounts::containsKey) == true
            val gross = relief == ReliefAtSource.GROSS_UP && kind == MovementKind.OWN && !fromPlan
            if (kind == MovementKind.OWN) paid += movement
            val total = totals[year] ?: YearMovements()
            totals[year] =
                when (kind) {
                    MovementKind.OWN -> total.copy(ownMinor = total.ownMinor + if (gross) UkPension.grossUp(amount) else amount)
                    MovementKind.EMPLOYER -> total.copy(employerMinor = total.employerMinor + amount)
                    MovementKind.GROWTH -> total.copy(growthMinor = total.growthMinor + amount)
                    MovementKind.ROLLOVER -> total.copy(rolloverMinor = total.rolloverMinor + amount)
                    MovementKind.WITHDRAWAL -> total.copy(withdrawnMinor = total.withdrawnMinor - amount)
                    MovementKind.RELIEF -> if (relief == ReliefAtSource.GROSS_UP) total else total.copy(ownMinor = total.ownMinor + amount)
                }
        }
        return totals
    }
}
