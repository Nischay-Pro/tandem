@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.api.client.BudgetChangeHistory
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.planning.Undone
import app.tandemforactual.ui.core.ACCOUNTS_SCOPE
import app.tandemforactual.ui.core.CATEGORIES_FIELD
import app.tandemforactual.ui.core.SCHEDULES_NEXT_DATE_TABLE
import app.tandemforactual.ui.core.TRANSACTIONS_FIELD
import app.tandemforactual.ui.core.format.platformFormatTimeAtEpochMilliseconds
import app.tandemforactual.ui.core.format.platformIsoDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_history_and_more
import app.tandemforactual.ui.generated.resources.sync_history_empty_detail
import app.tandemforactual.ui.generated.resources.sync_history_empty_title
import app.tandemforactual.ui.generated.resources.sync_history_error_detail
import app.tandemforactual.ui.generated.resources.sync_history_error_title
import app.tandemforactual.ui.generated.resources.sync_history_hide_details
import app.tandemforactual.ui.generated.resources.sync_history_not_updated
import app.tandemforactual.ui.generated.resources.sync_history_show_details
import app.tandemforactual.ui.generated.resources.sync_history_undo_action
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.LayoutDashboard
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PiggyBank
import com.composables.icons.lucide.Puzzle
import com.composables.icons.lucide.Undo2
import com.composables.icons.lucide.Wand
import org.jetbrains.compose.resources.stringResource

internal fun LazyListScope.changeFilterItem(
    filter: ChangeFilter,
    onFilter: (ChangeFilter) -> Unit,
) {
    item(key = "filters") {
        WrappingFilterPills(
            ChangeFilter.entries.map { it to stringResource(it.label) },
            filter,
            onFilter,
            modifier = Modifier.padding(bottom = TandemSpacing.small),
        )
    }
}

/** Each change set under a header for the day it was made. */
internal fun LazyListScope.changeSetItems(
    visible: List<ChangeSet>,
    row: @Composable (ChangeSet) -> Unit,
) {
    var lastDay: String? = null
    visible.forEach { set ->
        val day = platformIsoDateAtEpochMilliseconds(set.millis)
        if (day != lastDay) {
            lastDay = day
            item(key = "day-$day") { DayHeader(day) }
        }
        item(key = set.key) { row(set) }
    }
}

/** Says the list may be missing Actual's newer changes. */
internal fun LazyListScope.changeHistoryStaleItem(stale: Boolean) {
    if (!stale) return
    item(key = "stale") { InlineMessage(stringResource(Res.string.sync_history_not_updated), InlineMessageKind.WARNING) }
}

internal fun LazyListScope.changeHistoryStatusItems(
    history: BudgetChangeHistory?,
    loading: Boolean,
    isEmpty: Boolean,
    /** An empty list says nothing while waiting changes may still be unread. */
    queueRead: Boolean,
) {
    when {
        loading && (history == null || isEmpty) -> {
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(TandemSpacing.extraLarge), contentAlignment = Alignment.Center) {
                    TandemLoadingIndicator(Modifier.size(24.dp), tandemPalette.accent, 2.dp)
                }
            }
        }

        history == null -> {
            item(key = "error") {
                EmptyStateCard(stringResource(Res.string.sync_history_error_title), stringResource(Res.string.sync_history_error_detail))
            }
        }

        isEmpty && queueRead -> {
            item(key = "empty") {
                EmptyStateCard(stringResource(Res.string.sync_history_empty_title), stringResource(Res.string.sync_history_empty_detail))
            }
        }
    }
}

@Composable
private fun DayHeader(isoDay: String) {
    val today = platformTodayIsoDate()
    val dateLabels = transactionDateLabels()
    Text(
        when (isoDay) {
            today -> dateLabels.today
            else -> formatLiveDate(isoDay)
        },
        Modifier.padding(top = TandemSpacing.medium, bottom = TandemSpacing.xxSmall),
        color = tandemPalette.muted,
        fontSize = TandemTypography.label,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
internal fun ChangeRow(
    set: ChangeSet,
    texts: ChangeTexts,
    look: UndoLook,
    deviceLabel: String,
    expanded: Boolean,
    canUndo: Boolean,
    undoing: Boolean,
    onToggle: () -> Unit,
    onUndo: () -> Unit,
) {
    val palette = tandemPalette
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TandemShapes.large))
            .background(if (expanded) palette.surface else palette.background)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(if (expanded) Res.string.sync_history_hide_details else Res.string.sync_history_show_details),
                onClick = onToggle,
            ).padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.medium),
    ) {
        ChangeRowHeader(set, look, deviceLabel)
        AnimatedReveal(visible = expanded) {
            Column(Modifier.padding(top = TandemSpacing.medium), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                ChangeRowDetails(set, texts)
                if (look.undone != Undone.WHOLE) {
                    TandemActionButton(
                        stringResource(Res.string.sync_history_undo_action),
                        TandemActionButtonTone.NEUTRAL,
                        Modifier.fillMaxWidth().padding(top = TandemSpacing.small),
                        icon = Lucide.Undo2,
                        enabled = canUndo && !undoing,
                        loading = undoing,
                        onClick = onUndo,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChangeRowHeader(
    set: ChangeSet,
    look: UndoLook,
    deviceLabel: String,
) {
    val palette = tandemPalette
    val meta = "${platformFormatTimeAtEpochMilliseconds(set.millis)} · $deviceLabel"
    Row(rowSentence(set, look, meta), verticalAlignment = Alignment.CenterVertically) {
        ChangeRowIcon(if (look.isUndo) Lucide.Undo2 else datasetIcon(set.rows.first().dataset), badged = look.undone != null)
        Column(Modifier.weight(1f).padding(start = TandemSpacing.medium)) {
            Text(
                look.title,
                color = if (look.undone == Undone.WHOLE) palette.muted else palette.text,
                fontSize = TandemTypography.action,
                fontWeight = FontWeight.Medium,
            )
            Text(meta, color = palette.muted, fontSize = TandemTypography.label)
            if (set.extension) ExtensionChangeLabel(Modifier.padding(top = TandemSpacing.xxSmall))
            AnimatedReveal(visible = look.undone != null) {
                UndoneLabel(look.undone ?: Undone.WHOLE, Modifier.padding(top = TandemSpacing.xxSmall))
            }
        }
    }
}

@Composable
private fun ChangeRowDetails(
    set: ChangeSet,
    texts: ChangeTexts,
) {
    val palette = tandemPalette
    set.rows.take(MAX_DETAIL_ROWS).forEach { row ->
        val details = texts.details(set, row)
        texts.rowName(set, row)?.takeIf { details.isNotEmpty() }?.let { name ->
            Text(name, color = palette.text, fontSize = TandemTypography.compactBody, fontWeight = FontWeight.Medium)
        }
        details.forEach { (label, value) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(DETAIL_LABEL_WEIGHT), color = palette.muted, fontSize = TandemTypography.compactBody)
                Text(
                    value,
                    Modifier.weight(DETAIL_VALUE_WEIGHT),
                    color = palette.text,
                    fontSize = TandemTypography.compactBody,
                )
            }
        }
    }
    if (set.rows.size > MAX_DETAIL_ROWS) {
        Text(
            stringResource(Res.string.sync_history_and_more, set.rows.size - MAX_DETAIL_ROWS),
            color = palette.muted,
            fontSize = TandemTypography.compactBody,
        )
    }
}

private const val MAX_DETAIL_ROWS = 6

private const val DETAIL_LABEL_WEIGHT = 0.4f

private const val DETAIL_VALUE_WEIGHT = 0.6f

private fun datasetIcon(dataset: String): ImageVector =
    when (dataset) {
        TRANSACTIONS_FIELD -> ConceptIcons.transaction
        "payees", "payee_mapping" -> ConceptIcons.payee
        CATEGORIES_FIELD, "category_groups", "category_mapping" -> ConceptIcons.category
        ACCOUNTS_SCOPE -> ConceptIcons.account
        "rules" -> Lucide.Wand
        "schedules", SCHEDULES_NEXT_DATE_TABLE -> Lucide.CalendarClock
        "dashboard" -> Lucide.LayoutDashboard
        "zero_budgets", "reflect_budgets", "zero_budget_months" -> Lucide.PiggyBank
        else -> if (dataset.startsWith("planning.") || dataset.startsWith("profile.")) Lucide.Puzzle else Lucide.FileText
    }
