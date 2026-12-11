package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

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
                .sortedWith { a, b -> naturalCompare(a.second, b.second) }
                .toMap()

        /** Tandem's guess at the relief payees, before the person picks them: names with "HMRC" or "tax relief". */
        fun guessRelief(payees: Map<String, String>): Set<String> =
            payees.filterValues { name -> "hmrc" in name.lowercase() || "tax relief" in name.lowercase() }.keys

        /** The budget's UK relief [setting], with the guessed relief payees while none are picked. */
        fun of(
            setting: UkReliefSetting?,
            profiles: List<RetirementProfile>,
            movements: Map<String, List<AccountMovement>>,
        ): UkPensionPayees =
            UkPensionPayees(
                setting?.relief ?: guessRelief(depositPayees(profiles, movements)),
                setting?.transfers.orEmpty(),
                setting?.straightAway == true,
            )
    }
}

/**
 * The budget's one UK relief setting, whichever UK pensions are set up: the payees picked for [relief] (null while Tandem's
 * guess stands) and [transfers], and whether the provider adds relief [straightAway] instead of when HMRC pays it.
 */
data class UkReliefSetting(
    val relief: Set<String>? = null,
    val transfers: Set<String> = emptySet(),
    val straightAway: Boolean = false,
) {
    fun toJson(): JsonObject =
        jsonOf(RELIEF to (relief?.let(::ids) ?: JsonNull), TRANSFERS to ids(transfers), STRAIGHT_AWAY to JsonPrimitive(straightAway))

    companion object {
        const val TYPE = "planning.uk_pension_relief"
        const val ID = "uk_pension_relief"
        const val RELIEF = "reliefPayees"
        const val TRANSFERS = "transferPayees"
        const val STRAIGHT_AWAY = "reliefStraightAway"

        fun fromJson(body: JsonObject): UkReliefSetting =
            UkReliefSetting(body.ids(RELIEF), body.ids(TRANSFERS).orEmpty(), body.text(STRAIGHT_AWAY) == "true")

        /** [latest] with only the fields that were edited, the non-null ones, replaced; null when nothing was edited. */
        fun edited(
            latest: UkReliefSetting?,
            relief: Set<String>?,
            transfers: Set<String>?,
            straightAway: Boolean?,
        ): UkReliefSetting? =
            if (relief == null && transfers == null && straightAway == null) {
                null
            } else {
                UkReliefSetting(
                    relief ?: latest?.relief,
                    transfers ?: latest?.transfers.orEmpty(),
                    (straightAway ?: latest?.straightAway) == true,
                )
            }

        private fun JsonObject.ids(name: String): Set<String>? =
            (this[name] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.toSet()

        private fun ids(values: Set<String>) = JsonArray(values.sorted().map(::JsonPrimitive))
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
