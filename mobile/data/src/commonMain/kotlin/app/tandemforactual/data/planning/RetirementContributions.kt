package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.ca.retirement.dpsp.Dpsp
import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import app.tandemforactual.data.regions.ca.retirement.rpp.Rpp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.eu.retirement.occupational.OccupationalPension
import app.tandemforactual.data.regions.eu.retirement.personal.PrivatePension
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.india.retirement.epf.Epf
import app.tandemforactual.data.regions.india.retirement.nps.Nps
import app.tandemforactual.data.regions.india.retirement.vpf.Vpf
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.uk.retirement.lisa.Lisa
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import app.tandemforactual.data.regions.us.retirement.gov457b.Governmental457b
import app.tandemforactual.data.regions.us.retirement.ira.Ira
import app.tandemforactual.data.regions.us.retirement.k401.K401

/** One transaction in a retirement account. [otherAccountId] is the account on the other side of a transfer. */
data class AccountMovement(
    val date: String,
    val amountMinor: Long,
    val payee: String? = null,
    val notes: String? = null,
    val otherAccountId: String? = null,
    val payeeId: String? = null,
)

/**
 * What a movement in a retirement account is, for counting only the money that uses up contribution room. [RELIEF] is the
 * basic-rate relief a UK provider claims from HMRC for relief at source.
 */
enum class MovementKind { OWN, EMPLOYER, GROWTH, ROLLOVER, WITHDRAWAL, RELIEF }

/** One plan year's money in and out of a retirement account, split by where it came from. */
data class YearMovements(
    val ownMinor: Long = 0,
    val employerMinor: Long = 0,
    val growthMinor: Long = 0,
    val rolloverMinor: Long = 0,
    val withdrawnMinor: Long = 0,
    /** Your part and the employer's of what went into an RRSP in the year's first 60 days, which can count toward the year before. */
    val firstDaysOwnMinor: Long = 0,
    val firstDaysEmployerMinor: Long = 0,
    /** The part of [ownMinor] paid into super as personal contributions you claim a deduction for, which are concessional. */
    val deductibleMinor: Long = 0,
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
    private val deductibleWords =
        words("(?<!non-)(?<!non )(?<!not )(?<!non-tax )(?<!non tax )(?<!not tax )deductible", "notice of intent")
    private val withdrawalWords = words("withdraw(?:s|n|al|als)?(?! fees?\\b)", "redemptions?", "payouts?")
    private val feeWords = words("fees?")
    private val netOfFee = words("(?:after|less|net of)(?:\\W+\\w+){0,3}?\\W+fees?")

    private val usPlans = setOf(K401.id, Ira.id, Governmental457b.id)
    private val ukPensions = setOf(Sipp.id, UkPension.id)
    private val caPensions = setOf(Rrsp.id, GroupRrsp.id, Rpp.id)
    private val auSuper = setOf(AuSuper.id, AuSuperNonConcessional.id)
    private val inProvidentFund = setOf(Epf.id, Vpf.id, Nps.id)
    private val euPensions = setOf(OccupationalPension.id, PrivatePension.id)

    /** The other plans each plan can move money into without it being new money there; every other move between plans is. */
    private val rollsInto =
        mapOf(
            K401.id to usPlans,
            Ira.id to usPlans,
            Governmental457b.id to usPlans,
            Sipp.id to ukPensions,
            UkPension.id to ukPensions,
            Lisa.id to setOf(Isa.id),
            Rrsp.id to caPensions,
            GroupRrsp.id to caPensions,
            Rpp.id to caPensions,
            Dpsp.id to caPensions,
            Fhsa.id to setOf(Rrsp.id, GroupRrsp.id),
            AuSuper.id to auSuper,
            AuSuperNonConcessional.id to auSuper,
            Epf.id to inProvidentFund,
            Vpf.id to inProvidentFund,
            OccupationalPension.id to euPensions,
            PrivatePension.id to euPensions,
        )

    private fun words(vararg forms: String) = Regex("\\b(?:" + forms.joinToString("|") + ")\\b")

    /**
     * How [plan] treats relief at source in an account linked to [accountPlans]. A workplace pension's card counts an account
     * also linked to a SIPP as workplace money, whose payroll deposits aren't grossed up.
     */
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
    ): Boolean = from == to || to in rollsInto[from].orEmpty()

    /** The plans each linked account holds, by account id. */
    fun linkedPlans(profiles: List<RetirementProfile>): Map<String, Set<String>> =
        profiles
            .flatMap { profile -> profile.accountIds.map { it to profile.planId } }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.toSet() }

    /**
     * Yearly totals across [accountIds], each read with [byPlanYear]. A move between two accounts linked to the same plan is a
     * rollover out of one and into the other, so it adds nothing and uses no room. [ukPayees] name relief and transfer payees.
     */
    fun acrossAccounts(
        plan: RetirementPlan,
        accountIds: Collection<String>,
        movements: Map<String, List<AccountMovement>>,
        planAccounts: Map<String, Set<String>>,
        ukPayees: UkPensionPayees,
    ): Map<Int, YearMovements> =
        RetirementRoom.merge(
            accountIds.distinct().map { id ->
                val relief = reliefAtSource(plan, planAccounts[id].orEmpty())
                byPlanYear(plan, movements[id].orEmpty(), planAccounts - id, relief, ukPayees)
            },
        )

    /**
     * [planAccounts] are the other linked accounts and their plans, from [linkedPlans]. In a UK pension, [ukPayees] names the
     * payees whose deposits from outside the budget are pensions transferred in or relief-at-source credits.
     */
    fun kind(
        movement: AccountMovement,
        plan: RetirementPlan,
        planAccounts: Map<String, Set<String>>,
        ukPayees: UkPensionPayees? = null,
    ): MovementKind {
        val text = listOfNotNull(movement.payee, movement.notes).joinToString(" ").lowercase()
        val otherPlans = movement.otherAccountId?.let(planAccounts::get)
        val outgoing = movement.amountMinor < 0
        return when {
            otherPlans != null -> transferKind(plan.id, otherPlans, outgoing)
            movement.otherAccountId == null && outgoing && withdrawalWords.containsMatchIn(text) -> MovementKind.WITHDRAWAL
            fromPayee(movement, ukPayees?.transfers) -> MovementKind.ROLLOVER
            fromPayee(movement, ukPayees?.relief) -> MovementKind.RELIEF
            movement.otherAccountId == null && growthWords.containsMatchIn(text) -> MovementKind.GROWTH
            movement.otherAccountId == null && outgoing && feeTakenOut(text) -> MovementKind.WITHDRAWAL
            movement.otherAccountId == null && feeWords.containsMatchIn(text) -> MovementKind.GROWTH
            outgoing -> MovementKind.WITHDRAWAL
            movement.otherAccountId == null && employerWords.containsMatchIn(text) -> MovementKind.EMPLOYER
            else -> MovementKind.OWN
        }
    }

    /**
     * Whether [movement], your own payment into [plan], is a personal super contribution you claim a deduction for: its payee
     * or notes say "deductible" or "notice of intent".
     */
    fun isDeductible(
        movement: AccountMovement,
        plan: RetirementPlan,
    ): Boolean =
        plan.id in auSuper &&
            deductibleWords.containsMatchIn(listOfNotNull(movement.payee, movement.notes).joinToString(" ").lowercase())

    /** Money taken out with a fee deducted from it, such as "after a 5 dollar fee", unless the line names a fee before that. */
    private fun feeTakenOut(text: String): Boolean =
        netOfFee.find(text)?.let { phrase -> feeWords.find(text.substring(0, phrase.range.first)) == null } == true

    private fun fromPayee(
        movement: AccountMovement,
        payees: Set<String>?,
    ): Boolean = movement.amountMinor > 0 && movement.otherAccountId == null && movement.payeeId?.let(payees.orEmpty()::contains) == true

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
     * account handles UK relief at source, with [ukPayees] naming its relief and transfer payees.
     */
    fun byPlanYear(
        plan: RetirementPlan,
        movements: List<AccountMovement>,
        planAccounts: Map<String, Set<String>>,
        relief: ReliefAtSource = ReliefAtSource.NONE,
        ukPayees: UkPensionPayees = UkPensionPayees(),
    ): Map<Int, YearMovements> {
        val payees = ukPayees.takeIf { relief != ReliefAtSource.NONE }
        val kinds = movements.sortedBy { it.date }.map { it to kind(it, plan, planAccounts, payees) }
        val payments = kinds.filter { it.second == MovementKind.OWN }.map { it.first }
        val counter =
            ReliefCounter(plan, relief, payments, ukPayees.reliefStraightAway) { it.otherAccountId?.let(planAccounts::containsKey) != true }
        val totals = mutableMapOf<Int, YearMovements>()
        val rrsp = plan == Rrsp || plan == GroupRrsp
        kinds.forEach { (movement, kind) ->
            val amount = movement.amountMinor
            val (year, counted) = if (kind == MovementKind.RELIEF) counter.credit(movement) else plan.planYear(movement.date) to amount
            if (counted == 0L) return@forEach
            val total = totals[year] ?: YearMovements()
            val paid = if (kind == MovementKind.OWN) counter.payment(movement) else 0L
            val deductible = if (kind == MovementKind.OWN && isDeductible(movement, plan)) paid else 0L
            totals[year] =
                when (kind) {
                    MovementKind.OWN -> total.copy(ownMinor = total.ownMinor + paid, deductibleMinor = total.deductibleMinor + deductible)
                    MovementKind.EMPLOYER -> total.copy(employerMinor = total.employerMinor + amount)
                    MovementKind.GROWTH -> total.copy(growthMinor = total.growthMinor + amount)
                    MovementKind.ROLLOVER -> total.copy(rolloverMinor = total.rolloverMinor + amount)
                    MovementKind.WITHDRAWAL -> total.copy(withdrawnMinor = total.withdrawnMinor - amount)
                    MovementKind.RELIEF -> total.copy(ownMinor = total.ownMinor + counted)
                }
            if (rrsp && Rrsp.inFirstDays(movement.date)) totals[year] = firstDays(totals.getValue(year), kind, paid, amount)
        }
        return totals
    }

    /** [total] with an RRSP deposit made in the year's first 60 days noted as such. */
    private fun firstDays(
        total: YearMovements,
        kind: MovementKind,
        paid: Long,
        amount: Long,
    ): YearMovements =
        when (kind) {
            MovementKind.OWN -> total.copy(firstDaysOwnMinor = total.firstDaysOwnMinor + paid)
            MovementKind.EMPLOYER -> total.copy(firstDaysEmployerMinor = total.firstDaysEmployerMinor + amount)
            else -> total
        }
}
