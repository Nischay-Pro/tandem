package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.CardNetwork
import app.tandemforactual.data.planning.resolveAccountKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

internal data class LiveCategorySummary(
    val id: String,
    val name: String,
    val assignedMinor: Long,
    val activityMinor: Long,
    val balanceMinor: Long,
    val carryover: Boolean = false,
    val pendingChanges: Boolean = false,
    val targetSnoozed: Boolean = false,
)

internal data class PendingCategorySummary(
    val groupId: String,
    val category: LiveCategorySummary,
)

internal fun BudgetRecordEntity.recordBody(): JsonObject? {
    val json = localJson ?: remoteJson ?: return null
    return try {
        kotlinx.serialization.json.Json
            .parseToJsonElement(json)
            .let { it as? JsonObject }
    } catch (_: Exception) {
        null
    }
}

internal fun BudgetRecordEntity.recordName(): String? = displayName?.takeIf { it.isNotBlank() }

internal fun JsonObject.stringValue(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

internal fun JsonObject.doubleValue(name: String): Double? =
    (this[name] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }?.takeIf { it.isFinite() }

internal fun JsonObject.longValue(name: String): Long? =
    (this[name] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }

internal fun JsonObject.booleanValue(name: String): Boolean? = (this[name] as? JsonPrimitive)?.booleanOrNull

/** Whether an account record is off budget; its transactions carry no category. */
internal fun JsonObject?.isOffBudgetAccount(): Boolean = this?.booleanValue("offbudget") == true || this?.booleanValue("offBudget") == true

internal fun budgetMonthCategoryCarryover(
    remoteJson: String?,
    categoryId: String,
): Boolean? {
    val month =
        remoteJson
            ?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
            ?: return null
    val groups = month["categoryGroups"] as? JsonArray ?: return null
    for (groupElement in groups) {
        val categories = (groupElement as? JsonObject)?.get("categories") as? JsonArray ?: continue
        for (categoryElement in categories) {
            val category = categoryElement as? JsonObject ?: continue
            if (category.stringValue("id") == categoryId) return category.booleanValue("carryover")
        }
    }
    return null
}

internal fun liveAccountSummaries(
    accountRecords: List<BudgetRecordEntity>,
    accountGroupRecords: List<BudgetRecordEntity> = emptyList(),
    nameOverrides: Map<String, String> = emptyMap(),
    closedOverrides: Map<String, Boolean> = emptyMap(),
    accountKinds: Map<String, AccountKind> = emptyMap(),
    cardNetworks: Map<String, CardNetwork> = emptyMap(),
): List<LiveAccountSummary> {
    val groupNames = accountGroupRecords.associate { it.recordId to (it.recordName() ?: it.recordId) }
    return accountRecords.mapNotNull { record ->
        val body = record.recordBody() ?: return@mapNotNull null
        val accountGroupId = body.stringValue("account_group_id") ?: body.stringValue("accountGroupId")
        val name = nameOverrides[record.recordId] ?: record.recordName() ?: return@mapNotNull null
        val kind = resolveAccountKind(accountKinds[record.recordId], name, body.stringValue("official_name"), body.stringValue("type"))
        LiveAccountSummary(
            id = record.recordId,
            name = name,
            balanceMinor = body.longValue("balance_current"),
            kind = kind.kind,
            kindChosen = kind.chosen,
            cardNetwork = cardNetworks[record.recordId]?.takeIf { kind.kind == AccountKind.CREDIT_CARD },
            offBudget = body.booleanValue("offbudget") ?: body.booleanValue("offBudget") ?: false,
            closed = closedOverrides[record.recordId] ?: body.booleanValue("closed") ?: false,
            accountGroupId = accountGroupId,
            accountGroupName = accountGroupId?.let(groupNames::get),
            sortOrder = body.doubleValue("sort_order"),
        )
    }
}

/** The account list group [account] sits in: its kind, or null once it is closed. */
internal fun liveAccountGroup(account: LiveAccountSummary): AccountKind? = account.kind.takeUnless { account.closed }
