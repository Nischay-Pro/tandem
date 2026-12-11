package app.tandemforactual.data.planning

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
 * and your employer's, so a relief credit counts when it arrives, in the tax year of the deposit before it.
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
    private val notReliefWords = words("no", "not", "non", "without", "excluding", "pending", "awaiting", "expected", "due", "to follow")
    private val transferWords = words("transfer(?:s|red)?", "rollovers?", "rolled over")
    private val withdrawalWords = words("withdraw(?:s|n|al|als)?(?! fees?\\b)", "redemptions?", "payouts?")

    /** Plans that only take tax-free transfers from the same plan; money moved in from another plan uses their room. */
    private val ownTransfersOnly = setOf(Tfsa.id, Fhsa.id, Hsa.id)

    private fun words(vararg forms: String) = Regex("\\b(?:" + forms.joinToString("|") + ")\\b")

    /** How [plan] treats relief at source in an account linked to [accountPlans]. */
    fun reliefAtSource(
        plan: RetirementPlan,
        accountPlans: Set<String>,
    ): ReliefAtSource =
        when {
            plan != Sipp && plan != UkPension -> ReliefAtSource.NONE
            Sipp.id in accountPlans -> ReliefAtSource.GROSS_UP
            UkPension.id in accountPlans -> ReliefAtSource.BY_PAYMENT_YEAR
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
     * [planAccounts] are the other linked accounts and their plans, from [linkedPlans]. With [reliefAtSource], a deposit from
     * outside the budget that names HMRC or tax relief, and doesn't say it's without or still waiting for it, is a relief credit.
     */
    fun kind(
        movement: AccountMovement,
        plan: RetirementPlan,
        planAccounts: Map<String, Set<String>>,
        reliefAtSource: Boolean = false,
    ): MovementKind {
        val text = text(movement)
        val otherPlans = movement.otherAccountId?.let(planAccounts::get)
        val outgoing = movement.amountMinor < 0
        return when {
            otherPlans != null -> transferKind(plan.id, otherPlans, outgoing)
            movement.otherAccountId == null && outgoing && withdrawalWords.containsMatchIn(text) -> MovementKind.WITHDRAWAL
            movement.otherAccountId == null && growthWords.containsMatchIn(text) -> MovementKind.GROWTH
            outgoing -> MovementKind.WITHDRAWAL
            movement.otherAccountId == null && employerWords.containsMatchIn(text) -> MovementKind.EMPLOYER
            reliefAtSource && movement.otherAccountId == null && isReliefCredit(text) -> MovementKind.RELIEF
            else -> MovementKind.OWN
        }
    }

    private fun isReliefCredit(text: String) = reliefWords.containsMatchIn(text) && !notReliefWords.containsMatchIn(text)

    /** A payment of yours, not money moved from another plan or a pension transferred in from outside the budget. */
    private fun paidByYou(
        movement: AccountMovement,
        planAccounts: Map<String, Set<String>>,
    ): Boolean = movement.otherAccountId?.let { it !in planAccounts } ?: !transferWords.containsMatchIn(text(movement))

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
        var paidIn: Int? = null
        movements.sortedBy { it.date }.forEach { movement ->
            val amount = movement.amountMinor
            val kind = kind(movement, plan, planAccounts, relief != ReliefAtSource.NONE)
            val year = paidIn.takeIf { kind == MovementKind.RELIEF } ?: plan.planYear(movement.date)
            if (kind == MovementKind.OWN || kind == MovementKind.EMPLOYER) paidIn = year
            val gross = relief == ReliefAtSource.GROSS_UP && kind == MovementKind.OWN && paidByYou(movement, planAccounts)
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
