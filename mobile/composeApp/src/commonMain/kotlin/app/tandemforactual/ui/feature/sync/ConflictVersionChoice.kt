@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedSignedCurrency
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.sync_conflict_already_removed
import app.tandemforactual.ui.generated.resources.sync_conflict_cant_keep_deleted
import app.tandemforactual.ui.generated.resources.sync_conflict_category_value
import app.tandemforactual.ui.generated.resources.sync_conflict_fields_edited
import app.tandemforactual.ui.generated.resources.sync_conflict_not_loaded
import app.tandemforactual.ui.generated.resources.sync_conflict_remove_from_actual
import app.tandemforactual.ui.generated.resources.sync_conflict_this_device
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_amount
import app.tandemforactual.ui.generated.resources.sync_field_category
import app.tandemforactual.ui.generated.resources.sync_field_cleared
import app.tandemforactual.ui.generated.resources.sync_field_date
import app.tandemforactual.ui.generated.resources.sync_field_notes
import app.tandemforactual.ui.generated.resources.sync_field_payee
import app.tandemforactual.ui.generated.resources.sync_value_delete
import app.tandemforactual.ui.generated.resources.sync_value_deleted
import app.tandemforactual.ui.generated.resources.sync_value_unavailable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.compose.resources.stringResource

/** The two versions of the transaction, this device and Actual, as selectable cards. */
@Composable
internal fun ConflictVersionChoice(
    operation: OutboxOperationEntity,
    record: BudgetRecordEntity?,
    review: ConflictReviewState,
    keptVersion: JsonObject?,
    actualVersion: JsonObject?,
    actualDeleted: Boolean,
    actualChanges: List<ConflictFieldComparison>,
    splitLines: SplitLineDifferences?,
    userEditedFields: Set<String>?,
    keptCategoryName: String,
    actualCategoryName: String,
    actualLabel: String,
    keepThisDeviceEnabled: Boolean,
    keepActualEnabled: Boolean,
    state: AppState,
) {
    val unavailable = stringResource(Res.string.sync_value_unavailable)

    fun amountOf(version: JsonObject?): String =
        (version?.get(AMOUNT_FIELD) as? JsonPrimitive)?.longOrNull?.let(state::maskedSignedCurrency) ?: unavailable
    val thisDeviceKeepable = operation.action == LocalWriteAction.DELETE.name || record?.remoteDeleted != true
    LaunchedEffect(operation.operationId, thisDeviceKeepable) {
        if (!thisDeviceKeepable) review.keepThisDevice = false
    }
    ConflictVersionCard(
        label = stringResource(Res.string.sync_conflict_this_device),
        amount =
            if (operation.action ==
                LocalWriteAction.DELETE.name
            ) {
                stringResource(Res.string.sync_value_delete)
            } else {
                amountOf(keptVersion)
            },
        detail = thisDeviceDetail(operation, thisDeviceKeepable, userEditedFields, keptCategoryName, splitLines?.thisDevice.orEmpty()),
        selected = review.keepThisDevice == true,
        enabled = keepThisDeviceEnabled,
    ) { review.keepThisDevice = true }
    ConflictVersionCard(
        label = actualLabel,
        amount = if (actualDeleted) stringResource(Res.string.sync_value_deleted) else amountOf(actualVersion),
        detail =
            when {
                actualDeleted -> {
                    stringResource(Res.string.sync_conflict_already_removed)
                }

                actualChanges.isNotEmpty() -> {
                    actualChanges.map { stringResource(Res.string.session_dot_pair, it.label, it.actualValue) }.joinToString("\n")
                }

                splitLines != null -> {
                    splitLines.actual.joinToString("\n")
                }

                actualVersion == null -> {
                    stringResource(Res.string.sync_conflict_not_loaded)
                }

                else -> {
                    stringResource(Res.string.sync_conflict_category_value, maskedName(actualCategoryName))
                }
            },
        selected = review.keepThisDevice == false,
        enabled = keepActualEnabled,
    ) { review.keepThisDevice = false }
}

@Composable
private fun conflictEditedFieldLabels(userEditedFields: Set<String>?): List<String> =
    userEditedFields
        .orEmpty()
        .mapNotNull { field ->
            when (field) {
                AMOUNT_FIELD -> stringResource(Res.string.sync_field_amount)
                CATEGORY_FIELD -> stringResource(Res.string.sync_field_category)
                PAYEE_FIELD -> stringResource(Res.string.sync_field_payee)
                DATE_FIELD -> stringResource(Res.string.sync_field_date)
                NOTES_FIELD -> stringResource(Res.string.sync_field_notes)
                ACCOUNT_FIELD -> stringResource(Res.string.sync_field_account)
                CLEARED_FIELD -> stringResource(Res.string.sync_field_cleared)
                else -> null
            }
        }.distinct()

@Composable
private fun thisDeviceDetail(
    operation: OutboxOperationEntity,
    thisDeviceKeepable: Boolean,
    userEditedFields: Set<String>?,
    keptCategoryName: String,
    splitLines: List<String>,
): String {
    val editedFields = conflictEditedFieldLabels(userEditedFields)
    val categoryLabel = stringResource(Res.string.sync_field_category)
    return when {
        operation.action == LocalWriteAction.DELETE.name -> {
            stringResource(Res.string.sync_conflict_remove_from_actual)
        }

        !thisDeviceKeepable -> {
            stringResource(Res.string.sync_conflict_cant_keep_deleted)
        }

        splitLines.isNotEmpty() -> {
            splitLines.joinToString("\n")
        }

        editedFields.isNotEmpty() && categoryLabel !in editedFields -> {
            stringResource(Res.string.sync_conflict_fields_edited, editedFields.joinToString(", "))
        }

        else -> {
            stringResource(Res.string.sync_conflict_category_value, maskedName(keptCategoryName))
        }
    }
}
