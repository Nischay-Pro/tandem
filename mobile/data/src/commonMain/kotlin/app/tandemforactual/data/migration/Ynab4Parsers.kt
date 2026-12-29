package app.tandemforactual.data.migration

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

private val MONTH_REGEX = Regex("""^\d{4}-(0[1-9]|1[0-2])$""")
private const val MONTH_PREFIX_LENGTH = 7
internal const val YMETA_NAME = "Budget.ymeta"
private const val YFULL_NAME = "Budget.yfull"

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
                val carryover =
                    when (sub.ynab4Text("overspendingHandling")?.lowercase()) {
                        "confined" -> true
                        "affectsbuffer" -> false
                        else -> null
                    }
                dedup[month to catId] = Ynab4MonthlyAllocation(month, catId, amount, carryover)
            }
    }
    return dedup.values.sortedBy { it.month }
}

internal fun JsonObject.ynab4Text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.ynab4Bool(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull ?: false

/**
 * The `Budget.yfull` Actual reads: that of the device with full knowledge that has seen the most changes. An archive
 * that lists no such device gets its largest budget file.
 */
internal fun selectBudgetYfull(
    entries: Map<String, ByteArray>,
    budgetPath: String?,
    dataFolder: String?,
): ByteArray {
    val device = budgetPath?.let { latestDevice(entries, it) }
    if (device != null) {
        val path = "$budgetPath/$device/$YFULL_NAME"
        return entries.entries.firstOrNull { it.key.equals(path, ignoreCase = true) }?.value
            ?: throw IllegalArgumentException("No Budget.yfull for the latest YNAB4 device")
    }
    val candidates =
        entries.filterKeys { it.endsWith("/$YFULL_NAME", ignoreCase = true) || it.equals(YFULL_NAME, ignoreCase = true) }
    val preferred =
        if (dataFolder == null) {
            candidates
        } else {
            candidates.filterKeys {
                it.contains("/$dataFolder/", ignoreCase = true) || it.startsWith("$dataFolder/", ignoreCase = true)
            }
        }
    return preferred.values.maxByOrNull { it.size } ?: throw IllegalArgumentException("No Budget.yfull found inside YNAB4 zip archive")
}

private fun latestDevice(
    entries: Map<String, ByteArray>,
    budgetPath: String,
): String? =
    entries
        .filterKeys { it.startsWith("$budgetPath/devices", ignoreCase = true) }
        .values
        .mapNotNull { bytes -> runCatching { Json.parseToJsonElement(decodeUtf8NoBom(bytes)) as? JsonObject }.getOrNull() }
        .filter { it.ynab4Bool("hasFullKnowledge") }
        .mapNotNull { device -> device.ynab4Text("deviceGUID")?.let { it to changesSeen(device.ynab4Text("knowledge").orEmpty()) } }
        .sortedBy { it.second }
        .lastOrNull()
        ?.first

/** `estimateRecentness`: the version numbers of `A-12,B-3` added up. */
private fun changesSeen(knowledge: String): Long = knowledge.split(',').sumOf { it.substringAfter('-', "").toLongOrNull() ?: 0L }
