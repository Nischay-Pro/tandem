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
import app.tandemforactual.ui.generated.resources.budget_named_hidden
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
    destinations: List<DeleteDestination>,
    selectedId: String?,
    showError: Boolean,
    onSelect: (String) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val hiddenLabel = stringResource(Res.string.budget_named_hidden)
    val choices = remember(destinations, hiddenLabel) { deleteDestinationChoices(destinations) { hiddenLabel.replace("%1\$s", it) } }
    val destination = destinations.firstOrNull { it.id == selectedId }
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

/** Each destination under its group's heading, marked hidden the way Actual's picker marks it. */
internal fun deleteDestinationChoices(
    destinations: List<DeleteDestination>,
    hiddenName: (String) -> String,
): Pair<List<SelectorItem>, List<SelectorGroup>> {
    fun item(destination: DeleteDestination) =
        SelectorItem(
            destination.id,
            if (destination.hidden || destination.groupHidden) hiddenName(destination.name) else destination.name,
            destination.balanceMinor,
        )
    val groups =
        destinations
            .groupBy({ it.groupName to it.groupHidden }, ::item)
            .map { (group, members) ->
                val (name, hidden) = group
                SelectorGroup(if (hidden) hiddenName(name) else name, members, key = "delete-group:$name", searchByTitle = true)
            }
    return destinations.map(::item) to groups
}
