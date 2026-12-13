package app.tandemforactual.ui.feature.sync
import androidx.compose.runtime.Composable
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.IMPORTED_PAYEE_COLUMN
import app.tandemforactual.ui.core.IMPORTED_PAYEE_FIELD
import app.tandemforactual.ui.core.IS_CHILD_FIELD
import app.tandemforactual.ui.core.IS_PARENT_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PARENT_ID_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.RECONCILED_FIELD
import app.tandemforactual.ui.core.SPLIT_CHILD_FIELD_NOT_EDITABLE_ERROR_CODE
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSFER_ID_FIELD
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
): String = conflictNamedValue(version.stringValue(CATEGORY_FIELD), categories, stringResource(Res.string.sync_value_uncategorized))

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
        if (AMOUNT_FIELD in fields) add(stringResource(Res.string.sync_field_amount))
        if (fields.any {
                it in
                    setOf(
                        PAYEE_FIELD,
                        IMPORTED_PAYEE_FIELD,
                        IMPORTED_PAYEE_COLUMN,
                    )
            }
        ) {
            add(stringResource(Res.string.sync_field_payee))
        }
        if (CATEGORY_FIELD in fields) add(stringResource(Res.string.sync_field_category))
        if (DATE_FIELD in fields) add(stringResource(Res.string.sync_field_date))
        if (ACCOUNT_FIELD in fields) add(stringResource(Res.string.sync_field_account))
        if (NOTES_FIELD in fields) add(stringResource(Res.string.sync_field_notes))
        if (fields.any { it in setOf(CLEARED_FIELD, RECONCILED_FIELD) }) add(stringResource(Res.string.sync_field_cleared))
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
            if (action == LocalWriteAction.DELETE.name && conflictingFields.isNotEmpty()) {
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

        SPLIT_CHILD_FIELD_NOT_EDITABLE_ERROR_CODE -> {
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
                    AMOUNT_FIELD -> {
                        stringResource(Res.string.sync_conflict_field_amount)
                    }

                    PAYEE_FIELD -> {
                        stringResource(Res.string.sync_conflict_field_payee)
                    }

                    CATEGORY_FIELD -> {
                        stringResource(Res.string.sync_conflict_field_category)
                    }

                    DATE_FIELD -> {
                        stringResource(Res.string.sync_conflict_field_date)
                    }

                    ACCOUNT_FIELD -> {
                        stringResource(Res.string.sync_conflict_field_account)
                    }

                    NOTES_FIELD -> {
                        stringResource(Res.string.sync_conflict_field_notes)
                    }

                    CLEARED_FIELD, RECONCILED_FIELD -> {
                        stringResource(Res.string.sync_conflict_field_cleared)
                    }

                    TRANSFER_ID_FIELD -> {
                        stringResource(Res.string.sync_conflict_field_transfer)
                    }

                    IS_PARENT_FIELD, IS_CHILD_FIELD, PARENT_ID_FIELD, SUBTRANSACTIONS_FIELD -> {
                        stringResource(
                            Res.string.sync_conflict_field_structure,
                        )
                    }

                    else -> {
                        null
                    }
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
        stringResource(Res.string.sync_field_amount) to (snapshot.longValue(AMOUNT_FIELD)?.let(formatAmount) ?: unavailable),
        stringResource(Res.string.sync_field_payee) to conflictPayeeValue(snapshot, names),
        stringResource(Res.string.sync_field_category) to
            conflictNamedValue(snapshot.stringValue(CATEGORY_FIELD), names.categories, stringResource(Res.string.sync_value_uncategorized)),
        stringResource(Res.string.sync_field_date) to (snapshot.stringValue(DATE_FIELD)?.let(formatDate) ?: unavailable),
        stringResource(Res.string.sync_field_account) to
            conflictNamedValue(snapshot.stringValue(ACCOUNT_FIELD), names.accounts, unavailable),
        stringResource(
            Res.string.sync_field_notes,
        ) to (snapshot.stringValue(NOTES_FIELD) ?: stringResource(Res.string.sync_value_no_notes)),
        stringResource(Res.string.sync_field_cleared) to conflictClearedValue(snapshot),
    )
}

@Composable
private fun conflictPayeeValue(
    snapshot: JsonObject,
    names: ConflictFieldNameLookup,
): String {
    val importedPayee = snapshot.stringValue(IMPORTED_PAYEE_FIELD) ?: snapshot.stringValue(IMPORTED_PAYEE_COLUMN)
    if (importedPayee != null) return importedPayee
    val payeeId = snapshot.stringValue(PAYEE_FIELD) ?: return stringResource(Res.string.sync_value_no_payee)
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
private fun conflictClearedValue(snapshot: JsonObject): String =
    when {
        snapshot.booleanValue(RECONCILED_FIELD) == true -> stringResource(Res.string.sync_value_reconciled)
        snapshot.booleanValue(CLEARED_FIELD) == true -> stringResource(Res.string.sync_value_cleared)
        snapshot.booleanValue(CLEARED_FIELD) == false -> stringResource(Res.string.sync_value_uncleared)
        else -> stringResource(Res.string.sync_value_unavailable)
    }
