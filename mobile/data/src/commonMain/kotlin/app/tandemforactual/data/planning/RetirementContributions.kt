package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.us.retirement.hsa.Hsa

/** One transaction in a retirement account. [otherAccountId] is the account on the other side of a transfer. */
data class AccountMovement(
    val date: String,
    val amountMinor: Long,
    val payee: String? = null,
    val notes: String? = null,
    val otherAccountId: String? = null,
)

/** What a movement in a retirement account is, for counting only the money that uses up contribution room. */
enum class MovementKind { OWN, EMPLOYER, GROWTH, ROLLOVER, WITHDRAWAL }

/** One plan year's money in and out of a retirement account, split by where it came from. */
data class YearMovements(
    val ownMinor: Long = 0,
    val employerMinor: Long = 0,
    val growthMinor: Long = 0,
    val rolloverMinor: Long = 0,
    val withdrawnMinor: Long = 0,
    /** The latest date your own money went in, for working out how much of the year's pay has been matched. */
    val lastOwnDate: String? = null,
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
    private val withdrawalWords = words("withdraw(?:s|n|al|als)?(?! fees?\\b)", "redemptions?", "payouts?")

    /** Plans that only take tax-free transfers from the same plan; money moved in from another plan uses their room. */
    private val ownTransfersOnly = setOf(Tfsa.id, Fhsa.id, Hsa.id)

    private fun words(vararg forms: String) = Regex("\\b(?:" + forms.joinToString("|") + ")\\b")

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
        RetirementRoom.merge(accountIds.distinct().map { id -> byPlanYear(plan, movements[id].orEmpty(), planAccounts - id) })

    /** [planAccounts] are the other linked accounts and their plans, from [linkedPlans]. */
    fun kind(
        movement: AccountMovement,
        plan: RetirementPlan,
        planAccounts: Map<String, Set<String>>,
    ): MovementKind {
        val text = listOfNotNull(movement.payee, movement.notes).joinToString(" ").lowercase()
        val otherPlans = movement.otherAccountId?.let(planAccounts::get)
        val outgoing = movement.amountMinor < 0
        return when {
            otherPlans != null -> transferKind(plan.id, otherPlans, outgoing)
            movement.otherAccountId == null && outgoing && withdrawalWords.containsMatchIn(text) -> MovementKind.WITHDRAWAL
            movement.otherAccountId == null && growthWords.containsMatchIn(text) -> MovementKind.GROWTH
            outgoing -> MovementKind.WITHDRAWAL
            movement.otherAccountId == null && employerWords.containsMatchIn(text) -> MovementKind.EMPLOYER
            else -> MovementKind.OWN
        }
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
     * linked to a plan, whose transfers in are rollovers or new contributions depending on the two plans.
     */
    fun byPlanYear(
        plan: RetirementPlan,
        movements: List<AccountMovement>,
        planAccounts: Map<String, Set<String>>,
    ): Map<Int, YearMovements> =
        movements
            .sortedBy { it.date }
            .groupBy { plan.planYear(it.date) }
            .mapValues { (_, list) ->
                list.fold(YearMovements()) { total, movement ->
                    val amount = movement.amountMinor
                    when (kind(movement, plan, planAccounts)) {
                        MovementKind.OWN -> total.copy(ownMinor = total.ownMinor + amount, lastOwnDate = movement.date)
                        MovementKind.EMPLOYER -> total.copy(employerMinor = total.employerMinor + amount)
                        MovementKind.GROWTH -> total.copy(growthMinor = total.growthMinor + amount)
                        MovementKind.ROLLOVER -> total.copy(rolloverMinor = total.rolloverMinor + amount)
                        MovementKind.WITHDRAWAL -> total.copy(withdrawnMinor = total.withdrawnMinor - amount)
                    }
                }
            }
}
