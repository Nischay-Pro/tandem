@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.ui.CategoryPickerContent
import app.tandemforactual.ui.core.ui.CategoryPickerDialog
import app.tandemforactual.ui.core.ui.categoryBalances
import app.tandemforactual.ui.core.ui.categoryLeading
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.rowsAmongFields
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_delete_must_select_category
import app.tandemforactual.ui.generated.resources.budget_move_find_category
import app.tandemforactual.ui.generated.resources.budget_move_no_categories
import app.tandemforactual.ui.generated.resources.budget_move_search_categories
import app.tandemforactual.ui.generated.resources.budget_move_transactions_to
import app.tandemforactual.ui.generated.resources.route_choose_category
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Tags
import org.jetbrains.compose.resources.stringResource

/**
 * Where a deleted category's or group's transactions and budgeted amounts go. Actual requires a category here, so there's
 * no leave-unassigned choice, and [showError] says so when the user goes on without one.
 */
@Composable
internal fun DeleteDestinationPicker(
    state: AppState,
    destinations: List<Pair<String, LiveCategorySummary>>,
    selectedId: String?,
    showError: Boolean,
    onSelect: (String) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val choices = remember(destinations) { deleteDestinationChoices(destinations) }
    val destination = destinations.firstOrNull { it.second.id == selectedId }?.second
    CompositionLocalProvider(*rowsAmongFields) {
        ListRow(
            stringResource(Res.string.budget_move_transactions_to),
            destination?.name ?: stringResource(Res.string.route_choose_category),
            leading = destination?.let { state.categoryLeading(it.id, it.name) } ?: RowLeading.Icon(Lucide.Tags),
            onClick = { picking = true },
        )
    }
    if (showError && destination == null) {
        InlineMessage(stringResource(Res.string.budget_delete_must_select_category), InlineMessageKind.ERROR)
    }
    CategoryPickerDialog(
        visible = picking,
        content =
            CategoryPickerContent(
                title = stringResource(Res.string.budget_move_transactions_to),
                searchLabel = stringResource(Res.string.budget_move_search_categories),
                searchPlaceholder = stringResource(Res.string.budget_move_find_category),
                noMatches = stringResource(Res.string.budget_move_no_categories),
                values = choices.first,
                groups = choices.second,
                balances = state.categoryBalances(),
            ),
        selectedId = selectedId.orEmpty(),
        onSelect = { item ->
            onSelect(item.id)
            picking = false
        },
        onDismiss = { picking = false },
    )
}

/** Each destination under its group's heading, for the category picker. */
internal fun deleteDestinationChoices(
    deleteDestinations: List<Pair<String, LiveCategorySummary>>,
): Pair<List<SelectorItem>, List<SelectorGroup>> {
    val items = deleteDestinations.map { (_, category) -> SelectorItem(category.id, category.name, category.balanceMinor) }
    val groups =
        deleteDestinations
            .groupBy({ it.first }, { (_, category) -> SelectorItem(category.id, category.name, category.balanceMinor) })
            .map { (name, members) -> SelectorGroup(name, members, key = "delete-group:$name", searchByTitle = true) }
    return items to groups
}

/** As Actual offers when a group goes: every category of the other groups of the same kind, income or expense. */
internal fun groupDeleteDestinations(
    groups: List<LiveCategoryGroupSummary>,
    group: LiveCategoryGroupSummary,
): List<Pair<String, LiveCategorySummary>> =
    groups
        .filter { it.id != group.id && it.isIncome == group.isIncome }
        .flatMap { destinationGroup -> destinationGroup.categories.map { destinationGroup.name to it } }
