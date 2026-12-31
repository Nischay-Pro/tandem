@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.data.store.PayeeDuplicateGroup
import app.tandemforactual.data.store.PayeeUsage
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.state.SelectorItem
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.maskedNameOr
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.sheets.ChoicePickerContent
import app.tandemforactual.ui.design.sheets.ChoicePickerSheet
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_name
import app.tandemforactual.ui.generated.resources.rules_cleanup_add_payee
import app.tandemforactual.ui.generated.resources.rules_cleanup_keep
import app.tandemforactual.ui.generated.resources.rules_cleanup_kept
import app.tandemforactual.ui.generated.resources.rules_cleanup_merge_into
import app.tandemforactual.ui.generated.resources.rules_cleanup_not_the_same
import app.tandemforactual.ui.generated.resources.rules_cleanup_set_aside
import app.tandemforactual.ui.generated.resources.rules_cleanup_transaction_count
import app.tandemforactual.ui.generated.resources.rules_find_payee
import app.tandemforactual.ui.generated.resources.session_dot_pair
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Merge
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.X
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PayeeGroupCard(
    group: PayeeDuplicateGroup,
    payees: List<PayeeUsage>,
    enabled: Boolean,
    onMerge: (PayeeDuplicateGroup) -> Unit,
    onNotDuplicates: () -> Unit,
) {
    var edit by remember(group) { mutableStateOf(PayeeGroupEdit()) }
    val result = group.edited(edit)
    val shown = (group.members + edit.added).distinctBy { it.id }
    val detail =
        group.stripped.takeIf { it.isNotEmpty() && !LocalMaskNames.current }?.let {
            stringResource(Res.string.rules_cleanup_set_aside, it.take(MAX_STRIPPED_SHOWN).joinToString(", "))
        }
    SectionCard(maskedName(result?.name ?: group.name), detail = detail) {
        shown.forEachIndexed { index, member ->
            if (index > 0) DividerLine()
            val kept = result?.keepId == member.id
            val count = pluralStringResource(Res.plurals.rules_cleanup_transaction_count, member.transactions, member.transactions)
            ToggleRow(
                maskedName(member.name),
                if (kept) stringResource(Res.string.rules_cleanup_kept, count) else count,
                checked = member.id !in edit.left,
                enabled = enabled,
            ) { on -> edit = edit.copy(left = if (on) edit.left - member.id else edit.left + member.id) }
        }
        DividerLine()
        result?.let { merged ->
            val kept = merged.members.first { it.id == merged.keepId }
            PayeeChoice(stringResource(Res.string.rules_cleanup_keep), Lucide.CircleCheck, kept, merged.members) { id ->
                edit = edit.copy(keepId = id)
            }
        }
        val addable = payees.filter { payee -> shown.none { it.id == payee.id } }.sortedBy { it.name.lowercase() }
        PayeeChoice(stringResource(Res.string.rules_cleanup_add_payee), Lucide.Plus, null, addable) { id ->
            payees.firstOrNull { it.id == id }?.let { edit = edit.copy(added = edit.added + it) }
        }
        SectionCardBody {
            PayeeNameField(edit.name ?: group.name) { edit = edit.copy(name = it) }
            ActionButtonRow {
                TandemActionButton(
                    stringResource(Res.string.rules_cleanup_merge_into, maskedName(result?.name ?: group.name)),
                    TandemActionButtonTone.PRIMARY,
                    icon = Lucide.Merge,
                    enabled = enabled && result != null,
                    onClick = { result?.let(onMerge) },
                )
                TandemActionButton(
                    stringResource(Res.string.rules_cleanup_not_the_same),
                    TandemActionButtonTone.NEUTRAL,
                    icon = Lucide.X,
                    enabled = enabled,
                    onClick = onNotDuplicates,
                )
            }
        }
    }
}

/** Hidden names stay dots until the field is being edited. */
@Composable
private fun PayeeNameField(
    name: String,
    onChange: (String) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    TextFieldCard(
        stringResource(Res.string.accounts_name),
        if (editing) name else maskedNameOr(name, ""),
        { if (it != MASKED_NAME) onChange(it) },
        TextFieldOptions(onFocusedChange = { editing = it }),
    )
}

@Composable
private fun PayeeChoice(
    label: String,
    icon: ImageVector,
    selected: PayeeUsage?,
    candidates: List<PayeeUsage>,
    onSelect: (String) -> Unit,
) {
    if (candidates.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    ListRow(label, trailing = selected?.let { chosenPayee(it) }, leading = RowLeading.Icon(icon), onClick = { expanded = true })
    ChoicePickerSheet(
        expanded,
        ChoicePickerContent(
            label,
            stringResource(Res.string.rules_find_payee),
            stringResource(Res.string.rules_find_payee),
            candidates.map { SelectorItem(it.id, it.name) },
        ),
        selected?.id.orEmpty(),
        {
            onSelect(it.id)
            expanded = false
        },
        { expanded = false },
    )
}

private const val MAX_STRIPPED_SHOWN = 4

/** The payee kept; masked, its transaction count says which one that is. */
@Composable
private fun chosenPayee(payee: PayeeUsage): String {
    if (!LocalMaskNames.current) return payee.name
    val count = pluralStringResource(Res.plurals.rules_cleanup_transaction_count, payee.transactions, payee.transactions)
    return stringResource(Res.string.session_dot_pair, maskedName(payee.name), count)
}
