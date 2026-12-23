@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.extractTagsFromText
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_action_duplicate
import app.tandemforactual.ui.generated.resources.activity_bulk_add_tag
import app.tandemforactual.ui.generated.resources.activity_bulk_delete_confirm
import app.tandemforactual.ui.generated.resources.activity_bulk_edit_title
import app.tandemforactual.ui.generated.resources.activity_bulk_link_schedule
import app.tandemforactual.ui.generated.resources.activity_bulk_mark_cleared
import app.tandemforactual.ui.generated.resources.activity_bulk_mark_uncleared
import app.tandemforactual.ui.generated.resources.activity_bulk_merge_same_amount
import app.tandemforactual.ui.generated.resources.activity_bulk_merge_select_two
import app.tandemforactual.ui.generated.resources.activity_bulk_move_to_account
import app.tandemforactual.ui.generated.resources.activity_bulk_no_tags
import app.tandemforactual.ui.generated.resources.activity_bulk_remove_tag
import app.tandemforactual.ui.generated.resources.activity_bulk_selected_total
import app.tandemforactual.ui.generated.resources.activity_bulk_set_category
import app.tandemforactual.ui.generated.resources.activity_bulk_set_payee
import app.tandemforactual.ui.generated.resources.rules_merge
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.Circle
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Eraser
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Merge
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Store
import com.composables.icons.lucide.Tags
import com.composables.icons.lucide.Trash2
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** One row of the bulk menu: what it says, and what tapping it does, or why it can't be used now. */
internal class ActivityBulkMenuEntry(
    val title: StringResource,
    val icon: ImageVector,
    val unavailable: StringResource? = null,
    val choice: ActivityBulkChoice,
)

/** Where a bulk menu row leads: a picker, an action that runs straight away, or the delete confirmation. */
internal sealed interface ActivityBulkChoice {
    data class Pick(
        val picker: ActivityBulkPicker,
    ) : ActivityBulkChoice

    data class Run(
        val action: ActivityBulkAction,
    ) : ActivityBulkChoice

    data object Delete : ActivityBulkChoice
}

/** The bulk menu's rows for [items], with merge offered only for two transactions of the same amount, as Actual does. */
internal fun activityBulkMenuEntries(items: List<ActivityBulkItem>): List<ActivityBulkMenuEntry> {
    val markCleared = items.any { !it.cleared }
    val mergeIssue =
        when {
            items.size != 2 -> Res.string.activity_bulk_merge_select_two
            items[0].amountMinor != items[1].amountMinor -> Res.string.activity_bulk_merge_same_amount
            else -> null
        }
    val hasTags = items.any { extractTagsFromText(it.notes).isNotEmpty() }
    return listOf(
        ActivityBulkMenuEntry(
            Res.string.activity_bulk_set_category,
            ConceptIcons.category,
            choice = ActivityBulkChoice.Pick(ActivityBulkPicker.CATEGORY),
        ),
        ActivityBulkMenuEntry(
            Res.string.activity_bulk_set_payee,
            ConceptIcons.payee,
            choice = ActivityBulkChoice.Pick(ActivityBulkPicker.PAYEE),
        ),
        ActivityBulkMenuEntry(
            Res.string.activity_bulk_move_to_account,
            ConceptIcons.account,
            choice = ActivityBulkChoice.Pick(ActivityBulkPicker.ACCOUNT),
        ),
        ActivityBulkMenuEntry(
            if (markCleared) Res.string.activity_bulk_mark_cleared else Res.string.activity_bulk_mark_uncleared,
            if (markCleared) Lucide.CircleCheck else Lucide.Circle,
            choice = ActivityBulkChoice.Run(ActivityBulkAction.Edit(BulkTransactionEdit.SetCleared(markCleared))),
        ),
        ActivityBulkMenuEntry(Res.string.activity_bulk_add_tag, Lucide.Hash, choice = ActivityBulkChoice.Pick(ActivityBulkPicker.ADD_TAG)),
        ActivityBulkMenuEntry(
            Res.string.activity_bulk_remove_tag,
            Lucide.Eraser,
            unavailable = Res.string.activity_bulk_no_tags.takeUnless { hasTags },
            choice = ActivityBulkChoice.Pick(ActivityBulkPicker.REMOVE_TAG),
        ),
        ActivityBulkMenuEntry(
            Res.string.activity_bulk_link_schedule,
            Lucide.CalendarClock,
            choice = ActivityBulkChoice.Pick(ActivityBulkPicker.SCHEDULE),
        ),
        ActivityBulkMenuEntry(
            Res.string.accounts_import_action_duplicate,
            Lucide.Copy,
            choice = ActivityBulkChoice.Run(ActivityBulkAction.Duplicate),
        ),
        ActivityBulkMenuEntry(
            Res.string.rules_merge,
            Lucide.Merge,
            unavailable = mergeIssue,
            choice = ActivityBulkChoice.Run(ActivityBulkAction.Merge),
        ),
        ActivityBulkMenuEntry(Res.string.activity_bulk_delete_confirm, Lucide.Trash2, choice = ActivityBulkChoice.Delete),
    )
}

/** Everything that can be done to the selected transactions at once, under a header with their count and total. */
@Composable
internal fun ActivityBulkMenu(
    visible: Boolean,
    items: List<ActivityBulkItem>,
    totalText: String,
    onDismiss: () -> Unit,
    onChoose: (ActivityBulkChoice) -> Unit,
) {
    TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
        val title = pluralStringResource(Res.plurals.activity_bulk_edit_title, items.size, formatInteger(items.size))
        SheetCard(
            scrollBody = false,
            maxWidth = 480.dp,
            spacing = TandemSpacing.small,
            header = { TandemModalHeader(title, onClose = onDismiss, leadingIcon = Lucide.Pencil) },
        ) {
            ListRow(
                stringResource(Res.string.activity_bulk_selected_total),
                trailing = totalText,
                leading = RowLeading.None,
                options = ListRowOptions(showChevron = false),
            )
            DividerLine()
            Column(Modifier.weight(1f, fill = false).heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                activityBulkMenuEntries(items).forEachIndexed { index, entry ->
                    if (index > 0) DividerLine()
                    val available = entry.unavailable == null
                    ListRow(
                        stringResource(entry.title),
                        subtitle = entry.unavailable?.let { stringResource(it) },
                        leading = RowLeading.Icon(entry.icon),
                        options =
                            ListRowOptions(
                                titleColor = if (entry.choice is ActivityBulkChoice.Delete) tandemPalette.negative else null,
                                muted = !available,
                                showChevron = available && entry.choice is ActivityBulkChoice.Pick,
                            ),
                        onClick = if (available) ({ onChoose(entry.choice) }) else null,
                    )
                }
            }
        }
    }
}
