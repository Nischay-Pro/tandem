@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.IS_CHILD_FIELD
import app.tandemforactual.ui.core.IS_PARENT_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PARENT_ID_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.RECONCILED_FIELD
import app.tandemforactual.ui.core.SPLIT_CHILD_FIELD_NOT_EDITABLE_ERROR_CODE
import app.tandemforactual.ui.core.SPLIT_TRANSFER_UNSUPPORTED_ERROR_CODE
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TRANSFER_ID_FIELD
import app.tandemforactual.ui.generated.resources.Res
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
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_already_exists
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_changed_fields
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_delete_versus_edit
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_deleted_remotely
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_same_details
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_structure_changed
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_transfer_changed
import app.tandemforactual.ui.generated.resources.sync_conflict_reason_transfer_incomplete
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_account_closed
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_account_not_found
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_category_hidden
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_category_not_found
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_default
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_new
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_payee_not_found
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_split_child
import app.tandemforactual.ui.generated.resources.sync_rejected_reason_split_transfer
import org.jetbrains.compose.resources.stringResource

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
internal fun rejectedTransactionReferenceMessage(
    errorCode: String?,
    newTransaction: Boolean = false,
): String =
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

        SPLIT_TRANSFER_UNSUPPORTED_ERROR_CODE -> {
            stringResource(Res.string.sync_rejected_reason_split_transfer)
        }

        else -> {
            stringResource(if (newTransaction) Res.string.sync_rejected_reason_new else Res.string.sync_rejected_reason_default)
        }
    }

@Composable
private fun changedFieldReason(conflictingFields: List<String>): String {
    val labels = conflictingFields.mapNotNull { field -> changedFieldLabels[field]?.let { stringResource(it) } }.distinct()
    if (labels.isEmpty()) return stringResource(Res.string.sync_conflict_reason_same_details)
    val details =
        when (labels.size) {
            1 -> labels.single()
            2 -> stringResource(Res.string.sync_conflict_fields_pair, labels[0], labels[1])
            else -> stringResource(Res.string.sync_conflict_fields_list, labels.dropLast(1).joinToString(", "), labels.last())
        }
    return stringResource(Res.string.sync_conflict_reason_changed_fields, details)
}

private val changedFieldLabels =
    mapOf(
        AMOUNT_FIELD to Res.string.sync_conflict_field_amount,
        PAYEE_FIELD to Res.string.sync_conflict_field_payee,
        CATEGORY_FIELD to Res.string.sync_conflict_field_category,
        DATE_FIELD to Res.string.sync_conflict_field_date,
        ACCOUNT_FIELD to Res.string.sync_conflict_field_account,
        NOTES_FIELD to Res.string.sync_conflict_field_notes,
        CLEARED_FIELD to Res.string.sync_conflict_field_cleared,
        RECONCILED_FIELD to Res.string.sync_conflict_field_cleared,
        TRANSFER_ID_FIELD to Res.string.sync_conflict_field_transfer,
        IS_PARENT_FIELD to Res.string.sync_conflict_field_structure,
        IS_CHILD_FIELD to Res.string.sync_conflict_field_structure,
        PARENT_ID_FIELD to Res.string.sync_conflict_field_structure,
        SUBTRANSACTIONS_FIELD to Res.string.sync_conflict_field_structure,
    )
