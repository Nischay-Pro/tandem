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
import app.tandemforactual.ui.core.ui.maskedName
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

/** The actions that set a category, payee or account: the last one for each field, which is the one Actual keeps. */
internal fun RuleDraft.previewedChanges(): List<RuleActionDraft> =
    actions
        .filter { it.kind.usesId && it.id.isNotBlank() }
        .associateBy { it.kind.field }
        .values
        .toList()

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
    var current by remember { mutableStateOf<Map<String, Map<String, String?>>>(emptyMap()) }
    val changes = draft.previewedChanges()
    LaunchedEffect(draft) {
        delay(PREVIEW_DEBOUNCE_MILLIS)
        val password = state.encryptedPassword.takeIf { it.isNotBlank() }
        val body = draft.toPreviewBody { text -> state.parseAmountMinorUnits(text) }
        val found = body?.let { mobileSession.insights.previewRule(state.selectedBudgetId, it, password, RULE_PREVIEW_LIMIT) }
        val ids = found?.map(HealthRow::id).orEmpty()
        val records =
            if (changes.isEmpty() || ids.isEmpty()) {
                emptyList()
            } else {
                mobileSession.repository?.findRecordsByIds(state.selectedBudgetId, TRANSACTION_RECORD, ids).orEmpty()
            }
        current =
            changes.mapNotNull { it.kind.field }.associateWith { field ->
                records.associate { it.recordId to it.recordBody()?.stringValue(field) }
            }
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
        RulePreviewRows(state, found, previewChangeLabels(changes, choices, current))
    }
}

/** The words for one action's change, with [from] standing in [changed] for what a transaction has now. */
internal data class PreviewWords(
    val target: String,
    val none: String,
    val unchanged: String,
    val changed: String,
    val from: String,
) {
    /** The change to a transaction holding [currentId], named [currentName] unless the choices lack it. */
    fun changeFrom(
        currentId: String?,
        targetId: String,
        currentName: String?,
    ): String =
        when {
            currentId == targetId -> unchanged
            currentId.isNullOrBlank() -> changed.replace(from, none)
            else -> currentName?.let { changed.replace(from, it) } ?: target
        }
}

/** Each matching transaction's changes in words, by transaction id, such as “Groceries → Eating out” or a payee's rename. */
@Composable
internal fun previewChangeLabels(
    changes: List<RuleActionDraft>,
    choices: RuleChoices,
    current: Map<String, Map<String, String?>>,
): Map<String, String> {
    val labels =
        changes.mapNotNull { change ->
            val field = change.kind.field ?: return@mapNotNull null
            val target = choices.name(field, change.id)?.let { maskedName(it) } ?: return@mapNotNull null
            val none = stringResource(if (field == CATEGORY_FIELD) Res.string.schedules_no_category else Res.string.accounts_no_payee)
            val words =
                PreviewWords(
                    target,
                    none,
                    stringResource(Res.string.rules_preview_unchanged, target),
                    stringResource(Res.string.rules_preview_change, PREVIEW_FROM_SLOT, target),
                    PREVIEW_FROM_SLOT,
                )
            current[field].orEmpty().mapValues { (_, id) ->
                val from = id?.let { choices.name(field, it) }?.let { maskedName(it) }
                words.changeFrom(id, change.id, from)
            }
        }
    return labels.flatMap { it.entries }.groupBy({ it.key }, { it.value }).mapValues { (_, parts) -> parts.joinToString(" · ") }
}

@Composable
internal fun RulePreviewRows(
    state: AppState,
    found: List<HealthRow>,
    changes: Map<String, String>,
) {
    var showAll by remember(found) { mutableStateOf(false) }
    val shown = if (showAll) found else found.take(PREVIEW_ROWS_SHOWN)
    Column {
        shown.forEachIndexed { index, row ->
            if (index > 0) DividerLine()
            ListRow(
                row.name ?: stringResource(Res.string.accounts_no_payee),
                listOfNotNull(row.date?.let(::formatLiveDate), row.account?.let { maskedName(it) }, changes[row.id]).joinToString(" · "),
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
