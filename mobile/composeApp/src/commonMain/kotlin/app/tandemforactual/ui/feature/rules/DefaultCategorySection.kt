@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.DEFAULT_CATEGORY_ACTION
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.manageBudgetPayee
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.ui.CategoryPickerContent
import app.tandemforactual.ui.core.ui.CategoryPickerDialog
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_move_find_category
import app.tandemforactual.ui.generated.resources.budget_move_no_categories
import app.tandemforactual.ui.generated.resources.budget_move_search_categories
import app.tandemforactual.ui.generated.resources.header_category
import app.tandemforactual.ui.generated.resources.rules_default_category
import app.tandemforactual.ui.generated.resources.rules_default_category_detail
import app.tandemforactual.ui.generated.resources.rules_no_default
import app.tandemforactual.ui.generated.resources.rules_save
import app.tandemforactual.ui.generated.resources.rules_saving
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The payee's default category, chosen in the searchable category picker and saved as a rule. */
@Composable
internal fun DefaultCategorySection(
    payee: ManagePayeeState,
    selectedPayee: Pair<String, String>,
    categoryOptions: List<Pair<String, String>>,
    selectedDefaultCategories: List<String>,
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
) {
    var picking by rememberSaveable(selectedPayee.first) { mutableStateOf(false) }
    val busy = mobileSession.isPerformingBudgetAction
    InlineMessage(stringResource(Res.string.rules_default_category_detail), InlineMessageKind.INFO)
    SurfaceCard {
        ListRow(
            stringResource(Res.string.header_category),
            categoryOptions.firstOrNull { it.first == payee.defaultCategoryDraft }?.second ?: stringResource(Res.string.rules_no_default),
            leading = RowLeading.Icon(ConceptIcons.category),
            onClick = { picking = true },
        )
    }
    CategoryPickerDialog(
        visible = picking,
        content =
            CategoryPickerContent(
                title = stringResource(Res.string.rules_default_category),
                searchLabel = stringResource(Res.string.budget_move_search_categories),
                searchPlaceholder = stringResource(Res.string.budget_move_find_category),
                noMatches = stringResource(Res.string.budget_move_no_categories),
                values = categoryOptions.map { (id, name) -> SelectorItem(id, name) },
                groups = emptyList(),
                balances = null,
            ),
        selectedId = payee.defaultCategoryDraft,
        onSelect = {
            payee.defaultCategoryDraft = it.id
            picking = false
        },
        onDismiss = { picking = false },
    )
    budgetActionFeedbackMessage(mobileSession)
    PayeeSheetActions(
        saveLabel = stringResource(if (busy) Res.string.rules_saving else Res.string.rules_save),
        saveEnabled =
            !state.readOnlyMode &&
                !busy &&
                selectedDefaultCategories.size <= 1 &&
                payee.defaultCategoryDraft != selectedDefaultCategories.singleOrNull().orEmpty(),
        busy = busy,
        onCancel = { payee.mode = "menu" },
    ) {
        scope.launch {
            val saved =
                mobileSession.budgetEdits.manageBudgetPayee(
                    state.selectedBudgetId,
                    selectedPayee.first,
                    DEFAULT_CATEGORY_ACTION,
                    null,
                    null,
                    state.encryptedPassword.takeIf { it.isNotBlank() },
                    payee.defaultCategoryDraft.ifBlank { null },
                )
            if (saved) payee.sheetVisible = false
        }
    }
}
