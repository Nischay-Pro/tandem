package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.TRACKING_BUDGET_TYPE
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.TYPE_FIELD
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_mutation_budget_type_item_envelope
import app.tandemforactual.ui.generated.resources.sync_mutation_budget_type_item_tracking
import app.tandemforactual.ui.generated.resources.sync_mutation_import_transaction_count
import kotlinx.serialization.json.JsonArray
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun budgetTypeItemText(mutation: QueuedBudgetReorder): String? =
    if (mutation.kind == BudgetReorderKind.SET_BUDGET_TYPE) {
        stringResource(
            if (mutationPayload(mutation)?.stringValue(TYPE_FIELD) == TRACKING_BUDGET_TYPE) {
                Res.string.sync_mutation_budget_type_item_tracking
            } else {
                Res.string.sync_mutation_budget_type_item_envelope
            },
        )
    } else {
        null
    }

@Composable
internal fun importedItemText(mutation: QueuedBudgetReorder): String? =
    (mutation.takeIf { it.kind == BudgetReorderKind.IMPORT_STATEMENT }?.let(::mutationPayload)?.get(TRANSACTIONS_FIELD) as? JsonArray)
        ?.size
        ?.let { pluralStringResource(Res.plurals.sync_mutation_import_transaction_count, it, formatInteger(it)) }
