@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.usage.UsageState
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.rememberRecordUsage
import kotlinx.coroutines.CoroutineScope

/**
 * Where deleting a category stands: [needsTransfer] is null while it's checked, and [nothingToMove] is set once the
 * check found nothing, so the confirmation can say so.
 */
internal class DeleteCategoryFlow(
    val needsTransfer: Boolean?,
    val nothingToMove: Boolean,
)

/** Whether a category with [usage] has transactions or budgeted amounts to move; when the count can't be read, it asks. */
internal fun deleteNeedsTransfer(usage: UsageState): Boolean? =
    when (usage) {
        UsageState.Checking -> null
        UsageState.Unavailable -> true
        is UsageState.Ready -> usage.usage.needsTransfer
    }

/**
 * Checks the category each time Delete is tapped, as Actual does: with something to move it asks where to, otherwise
 * it goes straight to the confirmation.
 */
@Composable
internal fun rememberDeleteCategoryFlow(
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary?,
    sheets: CategoryDetailSheetState,
): DeleteCategoryFlow {
    var nothingToMove by rememberSaveable(category?.id) { mutableStateOf(false) }
    val needsTransfer =
        if (sheets.showDeleteDialog && category != null) {
            deleteNeedsTransfer(rememberRecordUsage(mobileSession, state.selectedBudgetId, UsageSubject.CATEGORY, category.id))
        } else {
            null
        }
    LaunchedEffect(needsTransfer) {
        if (sheets.showDeleteDialog) nothingToMove = needsTransfer == false
        if (needsTransfer == false) {
            sheets.showDeleteDialog = false
            sheets.deleteDestinationId = null
            sheets.confirmCategoryDelete = true
        }
    }
    return DeleteCategoryFlow(needsTransfer, nothingToMove)
}

/** The delete sheet, shown only when there's something to move, and the confirmation after it. */
@Composable
internal fun CategoryDeleteSheets(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary?,
    deleteDestinations: List<Pair<String, LiveCategorySummary>>,
    sheets: CategoryDetailSheetState,
    scope: CoroutineScope,
) {
    val flow = rememberDeleteCategoryFlow(state, mobileSession, category, sheets)
    DeleteCategorySheet(
        visible = sheets.showDeleteDialog && category != null && flow.needsTransfer == true,
        state = state,
        mobileSession = mobileSession,
        category = category,
        deleteDestinations = deleteDestinations,
        sheets = sheets,
    )
    if (sheets.confirmCategoryDelete && category != null) {
        DeleteCategoryConfirmation(state, navigation, mobileSession, category, deleteDestinations, flow.nothingToMove, sheets, scope)
    }
}
