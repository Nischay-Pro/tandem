@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedSignedCurrency
import app.tandemforactual.ui.generated.resources.Res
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
import kotlinx.serialization.json.longOrNull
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
        (version?.get("amount") as? JsonPrimitive)?.longOrNull?.let(state::maskedSignedCurrency) ?: unavailable
    val thisDeviceKeepable = operation.action == LocalWriteAction.DELETE.name || record?.remoteDeleted != true
    LaunchedEffect(operation.operationId, thisDeviceKeepable) {
        if (!thisDeviceKeepable) review.keepThisDevice = false
    }
    val editedFields = conflictEditedFieldLabels(userEditedFields)
    val categoryLabel = stringResource(Res.string.sync_field_category)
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
        detail =
            when {
                operation.action == LocalWriteAction.DELETE.name -> {
                    stringResource(Res.string.sync_conflict_remove_from_actual)
                }

                !thisDeviceKeepable -> {
                    stringResource(Res.string.sync_conflict_cant_keep_deleted)
                }

                editedFields.isNotEmpty() && categoryLabel !in editedFields -> {
                    stringResource(Res.string.sync_conflict_fields_edited, editedFields.joinToString(", "))
                }

                else -> {
                    stringResource(Res.string.sync_conflict_category_value, keptCategoryName)
                }
            },
        selected = review.keepThisDevice == true,
        enabled = keepThisDeviceEnabled,
    ) { review.keepThisDevice = true }
    ConflictVersionCard(
        label = actualLabel,
        amount = if (actualDeleted) stringResource(Res.string.sync_value_deleted) else amountOf(actualVersion),
        detail =
            when {
                actualDeleted -> stringResource(Res.string.sync_conflict_already_removed)
                actualVersion == null -> stringResource(Res.string.sync_conflict_not_loaded)
                else -> stringResource(Res.string.sync_conflict_category_value, actualCategoryName)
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
                "amount" -> stringResource(Res.string.sync_field_amount)
                "category" -> stringResource(Res.string.sync_field_category)
                "payee" -> stringResource(Res.string.sync_field_payee)
                "date" -> stringResource(Res.string.sync_field_date)
                "notes" -> stringResource(Res.string.sync_field_notes)
                "account" -> stringResource(Res.string.sync_field_account)
                "cleared" -> stringResource(Res.string.sync_field_cleared)
                else -> null
            }
        }.distinct()
