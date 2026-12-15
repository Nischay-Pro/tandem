@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.HealthRow
import app.tandemforactual.data.actual.RULE_PREVIEW_LIMIT
import app.tandemforactual.data.store.findRecordsByIds
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_no_payee
import app.tandemforactual.ui.generated.resources.rules_preview_change
import app.tandemforactual.ui.generated.resources.rules_preview_count
import app.tandemforactual.ui.generated.resources.rules_preview_detail
import app.tandemforactual.ui.generated.resources.rules_preview_many
import app.tandemforactual.ui.generated.resources.rules_preview_none
import app.tandemforactual.ui.generated.resources.rules_preview_unchanged
import app.tandemforactual.ui.generated.resources.schedules_no_category
import app.tandemforactual.ui.generated.resources.sync_history_show_all
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val PREVIEW_DEBOUNCE_MILLIS = 400L
private const val PREVIEW_ROWS_SHOWN = 5
private const val PREVIEW_FROM_SLOT = "{from}"

/** The first action that sets a category, payee or account: the change each matching transaction would show. */
internal fun RuleDraft.previewedChange(): RuleActionDraft? = actions.firstOrNull { it.kind.usesId && it.id.isNotBlank() }

/**
 * Shows which existing transactions the rule's conditions match while it's being edited, each with what it has now
 * next to what the rule would set.
 */
@Composable
internal fun RulePreview(
    state: AppState,
    mobileSession: TandemMobileSession,
    draft: RuleDraft,
    choices: RuleChoices,
) {
    var matches by remember { mutableStateOf<List<HealthRow>?>(null) }
    var current by remember { mutableStateOf<Map<String, String?>>(emptyMap()) }
    val change = draft.previewedChange()
    LaunchedEffect(draft) {
        delay(PREVIEW_DEBOUNCE_MILLIS)
        val password = state.encryptedPassword.takeIf { it.isNotBlank() }
        val body = draft.toPreviewBody { text -> state.parseAmountMinorUnits(text) }
        val found = body?.let { mobileSession.insights.previewRule(state.selectedBudgetId, it, password, RULE_PREVIEW_LIMIT) }
        val field = change?.kind?.field
        val ids = found?.map(HealthRow::id).orEmpty()
        val records =
            if (field == null ||
                ids.isEmpty()
            ) {
                null
            } else {
                mobileSession.repository?.findRecordsByIds(state.selectedBudgetId, TRANSACTION_RECORD, ids)
            }
        current = records.orEmpty().associate { it.recordId to field?.let { name -> it.recordBody()?.stringValue(name) } }
        matches = found
    }
    val found = matches ?: return
    SectionCard(
        when (found.size) {
            0 -> stringResource(Res.string.rules_preview_none)
            RULE_PREVIEW_LIMIT -> stringResource(Res.string.rules_preview_many)
            else -> pluralStringResource(Res.plurals.rules_preview_count, found.size, formatInteger(found.size))
        },
        stringResource(Res.string.rules_preview_detail),
    ) {
        RulePreviewRows(state, found, change?.let { previewChangeLabels(it, choices, current) })
    }
}

/** Each matching transaction's change in words, by transaction id, such as “Groceries → Eating out”. */
@Composable
private fun previewChangeLabels(
    change: RuleActionDraft,
    choices: RuleChoices,
    current: Map<String, String?>,
): Map<String, String> {
    val field = change.kind.field ?: return emptyMap()
    val target = choices.name(field, change.id) ?: return emptyMap()
    val none = stringResource(if (field == CATEGORY_FIELD) Res.string.schedules_no_category else Res.string.accounts_no_payee)
    val unchanged = stringResource(Res.string.rules_preview_unchanged, target)
    val changed = stringResource(Res.string.rules_preview_change, PREVIEW_FROM_SLOT, target)
    return current.mapValues { (_, id) ->
        if (id == change.id) unchanged else changed.replace(PREVIEW_FROM_SLOT, id?.let { choices.name(field, it) } ?: none)
    }
}

@Composable
private fun RulePreviewRows(
    state: AppState,
    found: List<HealthRow>,
    changes: Map<String, String>?,
) {
    var showAll by remember(found) { mutableStateOf(false) }
    val shown = if (showAll) found else found.take(PREVIEW_ROWS_SHOWN)
    Column {
        shown.forEachIndexed { index, row ->
            if (index > 0) DividerLine()
            ListRow(
                row.name ?: stringResource(Res.string.accounts_no_payee),
                listOfNotNull(row.date?.let(::formatLiveDate), row.account, changes?.get(row.id)).joinToString(" · "),
                row.amount?.let(state::maskedCurrency),
                leading = RowLeading.Payee(row.name),
                options = ListRowOptions(showChevron = false, dense = true),
            )
        }
        if (shown.size < found.size) {
            DividerLine()
            ListRow(
                stringResource(Res.string.sync_history_show_all, found.size),
                leading = RowLeading.Icon(Lucide.ChevronDown),
                options = ListRowOptions(dense = true, showChevron = false),
                onClick = { showAll = true },
            )
        }
    }
}
