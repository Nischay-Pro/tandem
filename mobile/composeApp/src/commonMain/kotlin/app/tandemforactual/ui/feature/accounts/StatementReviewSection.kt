@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.api.client.StatementLedgerTransaction
import app.tandemforactual.data.actual.ActualImport
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.importing.StatementCandidate
import app.tandemforactual.ui.core.importing.StatementReview
import app.tandemforactual.ui.core.importing.StatementRowAction
import app.tandemforactual.ui.core.importing.StatementRowReview
import app.tandemforactual.ui.core.importing.StatementRowStatus
import app.tandemforactual.ui.core.importing.explanation
import app.tandemforactual.ui.core.importing.pairedRow
import app.tandemforactual.ui.core.importing.rowLabel
import app.tandemforactual.ui.core.importing.statementActionLabel
import app.tandemforactual.ui.core.importing.statementDayDistance
import app.tandemforactual.ui.core.ui.maskedNameOr
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.TextWithBadge
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.templates.ChoiceRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_action_duplicate
import app.tandemforactual.ui.generated.resources.accounts_import_action_later
import app.tandemforactual.ui.generated.resources.accounts_import_action_new
import app.tandemforactual.ui.generated.resources.accounts_import_already_in_actual
import app.tandemforactual.ui.generated.resources.accounts_import_candidate_paired
import app.tandemforactual.ui.generated.resources.accounts_import_candidate_reconciled
import app.tandemforactual.ui.generated.resources.accounts_import_candidate_similar
import app.tandemforactual.ui.generated.resources.accounts_import_filter_all
import app.tandemforactual.ui.generated.resources.accounts_import_filter_matched
import app.tandemforactual.ui.generated.resources.accounts_import_filter_new
import app.tandemforactual.ui.generated.resources.accounts_import_filter_review
import app.tandemforactual.ui.generated.resources.accounts_import_filter_skipped
import app.tandemforactual.ui.generated.resources.accounts_import_in_actual
import app.tandemforactual.ui.generated.resources.accounts_import_no_rows
import app.tandemforactual.ui.generated.resources.accounts_import_repeated
import app.tandemforactual.ui.generated.resources.accounts_import_reverse_signs
import app.tandemforactual.ui.generated.resources.accounts_import_show_more
import app.tandemforactual.ui.generated.resources.accounts_import_signs_reversed
import app.tandemforactual.ui.generated.resources.accounts_import_spending_positive
import app.tandemforactual.ui.generated.resources.accounts_import_transactions_in_actual
import app.tandemforactual.ui.generated.resources.accounts_no_payee
import app.tandemforactual.ui.generated.resources.session_undo
import app.tandemforactual.ui.generated.resources.sync_schedule_action_skip
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private enum class StatementReviewFilter {
    REVIEW,
    NEW,
    MATCHED,
    SKIPPED,
    ALL,
}

private const val STATEMENT_ROWS_PER_PAGE = 50

private fun StatementRowReview.needsDecision(): Boolean =
    status == StatementRowStatus.CHOOSE ||
        status == StatementRowStatus.GROUP ||
        (status == StatementRowStatus.DUPLICATE && !provenDuplicate)

private fun StatementReviewFilter.includes(
    row: StatementRowReview,
    action: StatementRowAction,
): Boolean =
    when (this) {
        StatementReviewFilter.REVIEW -> row.needsDecision()
        StatementReviewFilter.NEW -> action == StatementRowAction.Create
        StatementReviewFilter.MATCHED -> action is StatementRowAction.Match
        StatementReviewFilter.SKIPPED -> action == StatementRowAction.Duplicate
        StatementReviewFilter.ALL -> true
    }

/** Banners for a repeated statement or reversed signs, filters, and each row with its choices. */
@Composable
internal fun StatementReviewSection(
    review: StatementReview,
    actions: Map<Int, StatementRowAction>,
    flipSigns: Boolean,
    money: (Long) -> String,
    enabled: Boolean,
    callbacks: StatementImportCallbacks,
) {
    StatementReviewNotices(review, flipSigns, enabled, callbacks.onFlipSigns)
    val toReview = review.rows.count { it.needsDecision() }
    var filter by remember(review) {
        mutableStateOf(if (toReview > 0) StatementReviewFilter.REVIEW else StatementReviewFilter.ALL)
    }
    var limit by remember(review, filter) { mutableStateOf(STATEMENT_ROWS_PER_PAGE) }
    var expanded by remember(review) { mutableStateOf<Int?>(null) }

    fun count(filter: StatementReviewFilter) = review.rows.count { filter.includes(it, actions.getValue(it.index)) }
    val reviewLabel = stringResource(Res.string.accounts_import_filter_review, count(StatementReviewFilter.REVIEW))
    WrappingFilterPills(
        options =
            listOfNotNull(
                (StatementReviewFilter.REVIEW to reviewLabel).takeIf { toReview > 0 },
                StatementReviewFilter.ALL to stringResource(Res.string.accounts_import_filter_all, review.rows.size),
                StatementReviewFilter.MATCHED to
                    stringResource(Res.string.accounts_import_filter_matched, count(StatementReviewFilter.MATCHED)),
                StatementReviewFilter.NEW to stringResource(Res.string.accounts_import_filter_new, count(StatementReviewFilter.NEW)),
                StatementReviewFilter.SKIPPED to
                    stringResource(Res.string.accounts_import_filter_skipped, count(StatementReviewFilter.SKIPPED)),
            ),
        selected = filter,
        onSelect = { filter = it },
    )
    val shown = review.rows.filter { filter.includes(it, actions.getValue(it.index)) }
    if (shown.isEmpty()) {
        Text(stringResource(Res.string.accounts_import_no_rows), color = tandemPalette.muted, fontSize = TandemTypography.compactBody)
    }
    shown.take(limit).forEach { row ->
        StatementReviewRow(
            review = review,
            row = row,
            actions = actions,
            expanded = expanded == row.index,
            money = money,
            enabled = enabled,
            onToggle = { expanded = if (expanded == row.index) null else row.index },
            onAction = { action -> callbacks.onAction(row.index, action) },
        )
    }
    if (shown.size > limit) {
        TandemActionButton(
            stringResource(Res.string.accounts_import_show_more, minOf(STATEMENT_ROWS_PER_PAGE, shown.size - limit)),
            TandemActionButtonTone.NEUTRAL,
            modifier = Modifier.fillMaxWidth(),
            onClick = { limit += STATEMENT_ROWS_PER_PAGE },
        )
    }
}

@Composable
private fun StatementReviewNotices(
    review: StatementReview,
    flipSigns: Boolean,
    enabled: Boolean,
    onFlipSigns: () -> Unit,
) {
    when {
        review.repeatedStatement -> {
            InlineMessage(stringResource(Res.string.accounts_import_repeated), InlineMessageKind.INFO)
        }

        review.alreadyImported > 0 -> {
            InlineMessage(
                pluralStringResource(Res.plurals.accounts_import_already_in_actual, review.alreadyImported, review.alreadyImported),
                InlineMessageKind.INFO,
            )
        }
    }
    if (flipSigns) {
        InlineMessage(
            stringResource(Res.string.accounts_import_signs_reversed),
            InlineMessageKind.INFO,
            actionLabel = if (enabled) stringResource(Res.string.session_undo) else null,
            onAction = onFlipSigns,
        )
    } else if (review.spendingLooksPositive) {
        InlineMessage(
            stringResource(Res.string.accounts_import_spending_positive),
            InlineMessageKind.WARNING,
            actionLabel = if (enabled) stringResource(Res.string.accounts_import_reverse_signs) else null,
            onAction = onFlipSigns,
        )
    }
}

@Composable
private fun statusColor(action: StatementRowAction): Color =
    when (action) {
        is StatementRowAction.Match -> tandemPalette.positive
        StatementRowAction.Create -> tandemPalette.accent
        StatementRowAction.Duplicate -> tandemPalette.muted
        StatementRowAction.Later -> tandemPalette.warning
    }

@Composable
private fun StatementReviewRow(
    review: StatementReview,
    row: StatementRowReview,
    actions: Map<Int, StatementRowAction>,
    expanded: Boolean,
    money: (Long) -> String,
    enabled: Boolean,
    onToggle: () -> Unit,
    onAction: (StatementRowAction) -> Unit,
) {
    val action = actions.getValue(row.index)
    val payeeName = remember(row.row.payeeName) { ActualImport.titleCase(row.row.payeeName) }
    Column {
        ListRow(
            title = payeeName,
            trailing = money(row.row.amountMinor),
            leading = RowLeading.Payee(payeeName),
            options = ListRowOptions(showChevron = false, selected = expanded, animateChanges = true),
            onClick = onToggle,
            subtitleContent = {
                TextWithBadge(statementActionLabel(row, action).resolve(), badgeColor = statusColor(action)) {
                    Text(
                        "${displayTransactionDate(row.row.date)} · ${review.rowLabel(row.index).resolve()}",
                        color = tandemPalette.muted,
                        fontSize = TandemTypography.caption,
                    )
                }
            },
        )
        AnimatedReveal(expanded) {
            StatementRowChoices(review, row, actions, money, enabled, onAction)
        }
    }
}

@Composable
private fun ExistingTransactionText(existing: StatementLedgerTransaction) {
    Text(
        stringResource(
            Res.string.accounts_import_in_actual,
            maskedNameOr(existing.payeeName ?: existing.importedPayee, stringResource(Res.string.accounts_no_payee)),
            displayTransactionDate(existing.date),
        ),
        color = tandemPalette.text,
        fontSize = TandemTypography.compactBody,
    )
}

@Composable
private fun StatementRowChoices(
    review: StatementReview,
    row: StatementRowReview,
    actions: Map<Int, StatementRowAction>,
    money: (Long) -> String,
    enabled: Boolean,
    onAction: (StatementRowAction) -> Unit,
) {
    val action = actions.getValue(row.index)
    Column(
        Modifier.fillMaxWidth().padding(bottom = TandemSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Text(review.explanation(row, money).resolve(), color = tandemPalette.muted, fontSize = TandemTypography.compactBody)
        row.existing?.let { ExistingTransactionText(it) }
        if (row.candidates.isNotEmpty()) {
            Text(
                stringResource(Res.string.accounts_import_transactions_in_actual),
                color = tandemPalette.text,
                fontSize = TandemTypography.body,
                fontWeight = FontWeight.SemiBold,
            )
            row.candidates.forEach { candidate ->
                ChoiceRow(
                    title = "${candidateName(candidate)} · ${money(candidate.transaction.amountMinor)}",
                    subtitle = candidateDetail(review, candidate, actions.pairedRow(candidate.transaction.id, row.index)),
                    selected = action == StatementRowAction.Match(candidate.transaction.id),
                    onClick = { if (enabled) onAction(StatementRowAction.Match(candidate.transaction.id)) },
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                StatementRowAction.Create to stringResource(Res.string.accounts_import_action_new),
                StatementRowAction.Duplicate to
                    stringResource(
                        if (row.status == StatementRowStatus.IMPORTED) {
                            Res.string.sync_schedule_action_skip
                        } else {
                            Res.string.accounts_import_action_duplicate
                        },
                    ),
                StatementRowAction.Later to stringResource(Res.string.accounts_import_action_later),
            ).forEach { (choice, label) ->
                TandemActionButton(
                    label,
                    if (action == choice) TandemActionButtonTone.PRIMARY else TandemActionButtonTone.NEUTRAL,
                    modifier = Modifier.weight(1f),
                    enabled = enabled,
                    onClick = { onAction(choice) },
                )
            }
        }
    }
}

@Composable
private fun candidateName(candidate: StatementCandidate): String =
    maskedNameOr(
        candidate.transaction.payeeName?.takeIf(String::isNotBlank) ?: candidate.transaction.importedPayee,
        stringResource(Res.string.accounts_no_payee),
    )

@Composable
private fun candidateDetail(
    review: StatementReview,
    candidate: StatementCandidate,
    pairedRow: Int?,
): String {
    val similar = stringResource(Res.string.accounts_import_candidate_similar)
    val reconciled = stringResource(Res.string.accounts_import_candidate_reconciled)
    val paired = pairedRow?.let { stringResource(Res.string.accounts_import_candidate_paired, review.rowLabel(it).resolve()) }
    val distance = statementDayDistance(candidate.days).resolve()
    return buildList {
        add("${displayTransactionDate(candidate.transaction.date)}, $distance")
        if (candidate.sharedWords > 0) add(similar)
        if (candidate.transaction.reconciled) add(reconciled)
        paired?.let(::add)
    }.joinToString(" · ")
}
