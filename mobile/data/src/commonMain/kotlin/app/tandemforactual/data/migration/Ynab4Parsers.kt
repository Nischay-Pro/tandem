package app.tandemforactual.data.migration

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

private val MONTH_REGEX = Regex("""^\d{4}-(0[1-9]|1[0-2])$""")
private const val MONTH_PREFIX_LENGTH = 7

internal fun isSafeFolderSegment(segment: String): Boolean =
    segment.isNotBlank() &&
        segment != "." &&
        segment != ".." &&
        !segment.contains('/') &&
        !segment.contains('\\') &&
        !segment.contains('\u0000')

internal fun decodeUtf8NoBom(bytes: ByteArray): String = bytes.decodeToString().removePrefix("\uFEFF")

internal fun parseYnab4Accounts(array: JsonArray?): List<Ynab4Account> =
    array
        ?.mapNotNull { it as? JsonObject }
        ?.filterNot { it.ynab4Bool("isTombstone") }
        ?.mapNotNull { obj ->
            val id = obj.ynab4Text("entityId") ?: return@mapNotNull null
            val name = obj.ynab4Text("accountName") ?: return@mapNotNull null
            Ynab4Account(id, name, onBudget = obj.ynab4Bool("onBudget"), hidden = obj.ynab4Bool("hidden"))
        }.orEmpty()

internal fun parseYnab4Categories(array: JsonArray?): List<Ynab4Category> {
    val out = mutableListOf<Ynab4Category>()
    array?.mapNotNull { it as? JsonObject }?.filterNot { it.ynab4Bool("isTombstone") }?.forEach { group ->
        val groupName = group.ynab4Text("name") ?: return@forEach
        val isIncome = group.ynab4Text("type").equals("INFLOW", ignoreCase = true)
        (group["subCategories"] as? JsonArray)
            ?.mapNotNull { it as? JsonObject }
            ?.filterNot { it.ynab4Bool("isTombstone") }
            ?.forEach { sub ->
                val id = sub.ynab4Text("entityId") ?: return@forEach
                val name = sub.ynab4Text("name") ?: return@forEach
                out += Ynab4Category(id, groupName, name, isIncome)
            }
    }
    return out
}

internal fun parseYnab4Payees(array: JsonArray?): Map<String, String> =
    array
        ?.mapNotNull { it as? JsonObject }
        ?.filterNot { it.ynab4Bool("isTombstone") }
        ?.mapNotNull { obj ->
            val id = obj.ynab4Text("entityId") ?: return@mapNotNull null
            val name = obj.ynab4Text("name") ?: return@mapNotNull null
            id to name
        }?.toMap()
        .orEmpty()

internal fun parseYnab4MonthlyBudgets(
    array: JsonArray?,
    liveCategoryIds: Set<String>,
): List<Ynab4MonthlyAllocation> {
    val dedup = LinkedHashMap<Pair<String, String>, Ynab4MonthlyAllocation>()
    array?.mapNotNull { it as? JsonObject }?.filterNot { it.ynab4Bool("isTombstone") }?.forEach { monthObj ->
        val month = monthObj.ynab4Text("month")?.take(MONTH_PREFIX_LENGTH)?.takeIf { MONTH_REGEX.matches(it) } ?: return@forEach
        (monthObj["monthlySubCategoryBudgets"] as? JsonArray)
            ?.mapNotNull { it as? JsonObject }
            ?.filterNot { it.ynab4Bool("isTombstone") }
            ?.forEach { sub ->
                val catId = sub.ynab4Text("categoryId") ?: return@forEach
                if (catId !in liveCategoryIds) return@forEach
                val amount = parseMinorUnits(sub.ynab4Text("budgeted").orEmpty()) ?: return@forEach
                val carryover = sub.ynab4Text("overspendingHandling").equals("Confined", ignoreCase = true)
                dedup[month to catId] = Ynab4MonthlyAllocation(month, catId, amount, carryover)
            }
    }
    return dedup.values.toList()
}

internal fun JsonObject.ynab4Text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.ynab4Bool(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull ?: false
