package app.tandemforactual.ui.feature.sync
import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatDate
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_conflict_checking
import app.tandemforactual.ui.generated.resources.sync_conflict_field_account
import app.tandemforactual.ui.generated.resources.sync_conflict_field_amount
import app.tandemforactual.ui.generated.resources.sync_conflict_field_category
import app.tandemforactual.ui.generated.resources.sync_conflict_field_cleared
import app.tandemforactual.ui.generated.resources.sync_conflict_field_date
import app.tandemforactual.ui.generated.resources.sync_conflict_field_notes
import app.tandemforactual.ui.generated.resources.sync_conflict_field_payee
import app.tandemforactual.ui.generated.resources.sync_conflict_field_structure
import app.tandemforactual.ui.generated.resources.sync_conflict_field_transfer
import app.tandemforactual.ui.generated.resources.sync_conflict_fields_list
import app.tandemforactual.ui.generated.resources.sync_conflict_fields_pair
import app.tandemforactual.ui.generated.resources.sync_conflict_not_checked
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_already_exists
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_changed_fields
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_delete_versus_edit
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_deleted_remotely
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_same_details
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_structure_changed
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_transfer_changed
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_transfer_incomplete
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_amount
import app.tandemforactual.ui.generated.resources.sync_field_category
import app.tandemforactual.ui.generated.resources.sync_field_cleared
import app.tandemforactual.ui.generated.resources.sync_field_date
import app.tandemforactual.ui.generated.resources.sync_field_notes
import app.tandemforactual.ui.generated.resources.sync_field_payee
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_account_closed
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_account_not_found
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_category_hidden
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_category_not_found
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_default
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_payee_not_found
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_split_child
import app.tandemforactual.ui.generated.resources.sync_value_cleared
import app.tandemforactual.ui.generated.resources.sync_value_deleted
import app.tandemforactual.ui.generated.resources.sync_value_no_notes
import app.tandemforactual.ui.generated.resources.sync_value_no_payee
import app.tandemforactual.ui.generated.resources.sync_value_reconciled
import app.tandemforactual.ui.generated.resources.sync_value_unavailable
import app.tandemforactual.ui.generated.resources.sync_value_uncategorized
import app.tandemforactual.ui.generated.resources.sync_value_uncleared
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.stringResource

internal data class ConflictFieldComparison(
    val label: String,
    val editedValue: String,
    val actualValue: String,
)

internal data class ConflictFieldNameLookup(
    val payees: Map<String, String> = emptyMap(),
    val accounts: Map<String, String> = emptyMap(),
    val categories: Map<String, String> = emptyMap(),
)

@Composable
internal fun conflictActualAmountText(
    serverConfirmed: Boolean,
    isSyncing: Boolean,
    actualDeleted: Boolean,
    amount: Long?,
    formatAmount: (Long) -> String,
): String =
    when {
        serverConfirmed && actualDeleted -> stringResource(Res.string.sync_value_deleted)
        !serverConfirmed && isSyncing -> stringResource(Res.string.sync_conflict_checking)
        !serverConfirmed -> stringResource(Res.string.sync_conflict_not_checked)
        amount != null -> formatAmount(amount)
        else -> stringResource(Res.string.sync_value_unavailable)
    }

/** What keeping this device leaves in Actual: the edited fields laid over Actual's latest version. */
internal fun conflictKeptVersion(
    deviceVersion: JsonObject?,
    actualVersion: JsonObject?,
    patch: JsonObject?,
): JsonObject? =
    when {
        actualVersion != null && patch != null -> JsonObject(actualVersion + patch)
        else -> deviceVersion
    }

@Composable
internal fun conflictCategoryValue(
    version: JsonObject,
    categories: Map<String, String>,
): String = conflictNamedValue(version.stringValue("category"), categories, stringResource(Res.string.sync_value_uncategorized))

@Composable
internal fun conflictFieldComparisons(
    edited: JsonObject,
    actual: JsonObject,
    names: ConflictFieldNameLookup,
    formatAmount: (Long) -> String,
    formatDate: (String) -> String,
    userEditedFields: Set<String>? = null,
): List<ConflictFieldComparison> {
    val editedValues = conflictFieldValues(edited, names, formatAmount, formatDate)
    val actualFields = conflictFieldValues(actual, names, formatAmount, formatDate)
    val visibleLabels = userEditedFields?.let { conflictDisplayLabels(it) }
    return editedValues.mapNotNull { (label, editedValue) ->
        if (visibleLabels != null && label !in visibleLabels) return@mapNotNull null
        val actualValue = actualFields.getValue(label)
        if (editedValue == actualValue) {
            null
        } else {
            ConflictFieldComparison(label, editedValue, actualValue)
        }
    }
}

@Composable
private fun conflictDisplayLabels(fields: Set<String>): Set<String> =
    buildSet {
        if ("amount" in fields) add(stringResource(Res.string.sync_field_amount))
        if (fields.any { it in setOf("payee", "importedPayee", "imported_payee") }) add(stringResource(Res.string.sync_field_payee))
        if ("category" in fields) add(stringResource(Res.string.sync_field_category))
        if ("date" in fields) add(stringResource(Res.string.sync_field_date))
        if ("account" in fields) add(stringResource(Res.string.sync_field_account))
        if ("notes" in fields) add(stringResource(Res.string.sync_field_notes))
        if (fields.any { it in setOf("cleared", "reconciled") }) add(stringResource(Res.string.sync_field_cleared))
    }

@Composable
internal fun conflictReasonMessage(
    conflictType: String?,
    conflictingFields: List<String>,
    action: String,
    actualDeleted: Boolean,
): String? {
    if (actualDeleted || conflictType in setOf("deleted-remotely", "deleted-during-write", "delete-not-visible-after-sync")) {
        return stringResource(Res.string.sync_conflict_reason_deleted_remotely)
    }
    return when (conflictType) {
        "delete-versus-edit" -> {
            stringResource(Res.string.sync_conflict_reason_delete_versus_edit)
        }

        "same-field-edit", "changed-during-write", "stale-conflict" -> {
            changedFieldReason(conflictingFields)
        }

        "transaction-structure-changed-during-write" -> {
            stringResource(Res.string.sync_conflict_reason_structure_changed)
        }

        "transfer-pair-changed", "transfer-pair-changed-after-write" -> {
            stringResource(Res.string.sync_conflict_reason_transfer_changed)
        }

        "transfer-pair-incomplete", "transfer-pair-incomplete-after-write" -> {
            stringResource(Res.string.sync_conflict_reason_transfer_incomplete)
        }

        "transaction-id-already-exists" -> {
            stringResource(Res.string.sync_conflict_reason_already_exists)
        }

        else -> {
            if (action == "DELETE" && conflictingFields.isNotEmpty()) {
                stringResource(Res.string.sync_conflict_reason_delete_versus_edit)
            } else if (conflictingFields.isNotEmpty()) {
                changedFieldReason(conflictingFields)
            } else {
                null
            }
        }
    }
}

@Composable
internal fun rejectedTransactionReferenceMessage(errorCode: String?): String =
    when (errorCode) {
        "account-not-found" -> {
            stringResource(Res.string.sync_rejected_reason_account_not_found)
        }

        "account-closed" -> {
            stringResource(Res.string.sync_rejected_reason_account_closed)
        }

        "payee-not-found" -> {
            stringResource(Res.string.sync_rejected_reason_payee_not_found)
        }

        "category-not-found" -> {
            stringResource(Res.string.sync_rejected_reason_category_not_found)
        }

        "category-hidden" -> {
            stringResource(Res.string.sync_rejected_reason_category_hidden)
        }

        "split-child-field-not-editable" -> {
            stringResource(Res.string.sync_rejected_reason_split_child)
        }

        else -> {
            stringResource(Res.string.sync_rejected_reason_default)
        }
    }

@Composable
private fun changedFieldReason(conflictingFields: List<String>): String {
    val labels =
        conflictingFields
            .mapNotNull { field ->
                when (field) {
                    "amount" -> stringResource(Res.string.sync_conflict_field_amount)
                    "payee" -> stringResource(Res.string.sync_conflict_field_payee)
                    "category" -> stringResource(Res.string.sync_conflict_field_category)
                    "date" -> stringResource(Res.string.sync_conflict_field_date)
                    "account" -> stringResource(Res.string.sync_conflict_field_account)
                    "notes" -> stringResource(Res.string.sync_conflict_field_notes)
                    "cleared", "reconciled" -> stringResource(Res.string.sync_conflict_field_cleared)
                    "transferId" -> stringResource(Res.string.sync_conflict_field_transfer)
                    "isParent", "isChild", "parentId", "subtransactions" -> stringResource(Res.string.sync_conflict_field_structure)
                    else -> null
                }
            }.distinct()
    if (labels.isEmpty()) return stringResource(Res.string.sync_conflict_reason_same_details)
    val details =
        when (labels.size) {
            1 -> labels.single()
            2 -> stringResource(Res.string.sync_conflict_fields_pair, labels[0], labels[1])
            else -> stringResource(Res.string.sync_conflict_fields_list, labels.dropLast(1).joinToString(", "), labels.last())
        }
    return stringResource(Res.string.sync_conflict_reason_changed_fields, details)
}

@Composable
private fun conflictFieldValues(
    snapshot: JsonObject,
    names: ConflictFieldNameLookup,
    formatAmount: (Long) -> String,
    formatDate: (String) -> String,
): LinkedHashMap<String, String> {
    val unavailable = stringResource(Res.string.sync_value_unavailable)
    return linkedMapOf(
        stringResource(Res.string.sync_field_amount) to (snapshot.longValue("amount")?.let(formatAmount) ?: unavailable),
        stringResource(Res.string.sync_field_payee) to conflictPayeeValue(snapshot, names),
        stringResource(Res.string.sync_field_category) to
            conflictNamedValue(snapshot.stringValue("category"), names.categories, stringResource(Res.string.sync_value_uncategorized)),
        stringResource(Res.string.sync_field_date) to (snapshot.stringValue("date")?.let(formatDate) ?: unavailable),
        stringResource(Res.string.sync_field_account) to conflictNamedValue(snapshot.stringValue("account"), names.accounts, unavailable),
        stringResource(Res.string.sync_field_notes) to (snapshot.stringValue("notes") ?: stringResource(Res.string.sync_value_no_notes)),
        stringResource(Res.string.sync_field_cleared) to conflictClearedValue(snapshot),
    )
}

@Composable
private fun conflictPayeeValue(
    snapshot: JsonObject,
    names: ConflictFieldNameLookup,
): String {
    val importedPayee = snapshot.stringValue("importedPayee") ?: snapshot.stringValue("imported_payee")
    if (importedPayee != null) return importedPayee
    val payeeId = snapshot.stringValue("payee") ?: return stringResource(Res.string.sync_value_no_payee)
    return names.payees[payeeId] ?: stringResource(Res.string.sync_value_unavailable)
}

@Composable
private fun conflictNamedValue(
    id: String?,
    names: Map<String, String>,
    missingValue: String,
): String =
    when {
        id == null -> missingValue
        else -> names[id] ?: stringResource(Res.string.sync_value_unavailable)
    }

@Composable
private fun conflictClearedValue(snapshot: JsonObject): String {
    val cleared = snapshot.stringValue("cleared")?.lowercase()
    return when {
        snapshot.booleanValue("reconciled") == true || cleared == "reconciled" -> stringResource(Res.string.sync_value_reconciled)
        snapshot.booleanValue("cleared") == true || cleared == "cleared" -> stringResource(Res.string.sync_value_cleared)
        snapshot.booleanValue("cleared") == false || cleared == "uncleared" -> stringResource(Res.string.sync_value_uncleared)
        else -> stringResource(Res.string.sync_value_unavailable)
    }
}
