package app.tandemforactual.data.planning

import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Someone in a household sharing the budget. [sharePercent] is their part of the shared costs. */
data class HouseholdPerson(
    val id: String,
    val name: String,
    val sharePercent: Int,
)

/**
 * Who in the household owns which accounts and which categories hold shared costs. Tandem keeps this in its own
 * planning records; nothing about it is written to Actual.
 */
data class Household(
    val people: List<HouseholdPerson>,
    /** The person whose own account each account is, by account id; accounts left out are joint. */
    val accountOwners: Map<String, String>,
    val sharedCategoryIds: Set<String>,
) {
    fun ownerOf(accountId: String?): HouseholdPerson? = accountOwners[accountId]?.let { id -> people.firstOrNull { it.id == id } }

    /** An id no one in the household has yet. */
    fun nextPersonId(): String = "p${(people.mapNotNull { it.id.removePrefix("p").toIntOrNull() }.maxOrNull() ?: 0) + 1}"

    fun toJson(): JsonObject =
        jsonOf(
            "people" to
                JsonArray(
                    people.map {
                        jsonOf("id" to JsonPrimitive(it.id), "name" to JsonPrimitive(it.name), "share" to JsonPrimitive(it.sharePercent))
                    },
                ),
            "accounts" to JsonObject(accountOwners.mapValues { JsonPrimitive(it.value) }),
            "sharedCategories" to JsonArray(sharedCategoryIds.sorted().map(::JsonPrimitive)),
        )

    companion object {
        const val TYPE = "planning.household"
        const val ID = "household"

        fun fromJson(body: JsonObject): Household =
            Household(
                people =
                    (body["people"] as? JsonArray).orEmpty().mapNotNull { element ->
                        val person = element as? JsonObject ?: return@mapNotNull null
                        val id = person.text("id") ?: return@mapNotNull null
                        HouseholdPerson(id, person.text("name").orEmpty(), person.long("share")?.toInt()?.coerceIn(0, WHOLE_PERCENT) ?: 0)
                    },
                accountOwners =
                    (body["accounts"] as? JsonObject)
                        .orEmpty()
                        .mapNotNull { (account, owner) -> (owner as? JsonPrimitive)?.contentOrNull?.let { account to it } }
                        .toMap(),
                sharedCategoryIds =
                    (body["sharedCategories"] as? JsonArray).orEmpty().mapNotNullTo(mutableSetOf()) {
                        (it as? JsonPrimitive)?.contentOrNull
                    },
            )
    }
}

/** A payment that evens out the month's shared costs. */
data class Settlement(
    val fromPersonId: String,
    val toPersonId: String,
    val amountMinor: Long,
)

/** One month of household spending by whose account paid, and what evens out the shared costs. */
data class HouseholdMonth(
    /** Spending by person id; joint accounts' spending is under null. */
    val spentBy: Map<String?, Long>,
    /** Shared costs each person paid from their own accounts. */
    val sharedPaidBy: Map<String, Long>,
    /** Shared costs paid from joint accounts, which are already split. */
    val sharedFromJointMinor: Long,
    val settlements: List<Settlement>,
)

object HouseholdSpending {
    /**
     * [monthId]'s spending, counted as the reports do: off-budget accounts, transfers, split parents and income are left
     * out, and an uncategorized deposit is income rather than a refund.
     */
    fun month(
        household: Household,
        records: List<SearchableBudgetTransaction>,
        monthId: String,
        incomeCategoryIds: Set<String>,
        offBudgetAccountIds: Set<String>,
    ): HouseholdMonth {
        val spending =
            records.filter { record ->
                val amount = record.amountMinor ?: 0
                !record.isParent && record.transfer != true && record.recordDate?.startsWith(monthId) == true &&
                    record.accountId !in offBudgetAccountIds && record.categoryId !in incomeCategoryIds &&
                    (record.categoryId != null || amount < 0)
            }
        val spentBy =
            spending.groupBy { household.ownerOf(it.accountId)?.id }.mapValues { (_, list) ->
                -list.sumOf { it.amountMinor ?: 0 }
            }
        val (personal, joint) =
            spending.filter { it.categoryId in household.sharedCategoryIds }.partition {
                household.ownerOf(it.accountId) !=
                    null
            }
        val paidBy =
            personal.groupBy { household.ownerOf(it.accountId)?.id.orEmpty() }.mapValues { (_, list) ->
                -list.sumOf { it.amountMinor ?: 0 }
            }
        return HouseholdMonth(spentBy, paidBy, -joint.sumOf { it.amountMinor ?: 0 }, settle(household.people, paidBy))
    }

    /** Who pays whom so everyone's part of [paidBy]'s total matches their share; equal shares when none are set. */
    fun settle(
        people: List<HouseholdPerson>,
        paidBy: Map<String, Long>,
    ): List<Settlement> {
        val total = paidBy.values.sum()
        if (people.size < 2 || total <= 0) return emptyList()
        val weights = people.map { it.sharePercent.toLong() }.takeIf { it.sum() > 0 } ?: people.map { 1L }
        val parts = splitByWeight(total, weights)
        val balances = people.mapIndexed { index, person -> person.id to (paidBy[person.id] ?: 0) - parts[index] }
        val owing =
            balances
                .filter { it.second < 0 }
                .map { it.first to -it.second }
                .sortedByDescending { it.second }
                .toMutableList()
        val owed = balances.filter { it.second > 0 }.sortedByDescending { it.second }.toMutableList()
        val settlements = mutableListOf<Settlement>()
        while (owing.isNotEmpty() && owed.isNotEmpty()) {
            val (debtor, debt) = owing.first()
            val (creditor, credit) = owed.first()
            val amount = minOf(debt, credit)
            settlements += Settlement(debtor, creditor, amount)
            if (debt == amount) owing.removeAt(0) else owing[0] = debtor to debt - amount
            if (credit == amount) owed.removeAt(0) else owed[0] = creditor to credit - amount
        }
        return settlements
    }
}

/** [total] split in proportion to [weights], whole minor units, with the leftover cents going to the largest remainders. */
private fun splitByWeight(
    total: Long,
    weights: List<Long>,
): List<Long> {
    val sum = weights.sum()
    val exact = weights.map { total * it }
    val parts = exact.map { it / sum }.toMutableList()
    val order = exact.indices.sortedByDescending { exact[it] % sum }
    repeat((total - parts.sum()).toInt()) { parts[order[it]] += 1 }
    return parts
}
