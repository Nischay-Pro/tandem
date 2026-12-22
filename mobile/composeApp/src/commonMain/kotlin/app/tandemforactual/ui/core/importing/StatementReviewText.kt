package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.core.MATCH_WINDOW_DAYS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_action_duplicate
import app.tandemforactual.ui.generated.resources.accounts_import_action_later
import app.tandemforactual.ui.generated.resources.accounts_import_action_matched
import app.tandemforactual.ui.generated.resources.accounts_import_action_new
import app.tandemforactual.ui.generated.resources.accounts_import_already_in_actual_label
import app.tandemforactual.ui.generated.resources.accounts_import_apply_changes
import app.tandemforactual.ui.generated.resources.accounts_import_days_earlier
import app.tandemforactual.ui.generated.resources.accounts_import_days_later
import app.tandemforactual.ui.generated.resources.accounts_import_explain_already_imported
import app.tandemforactual.ui.generated.resources.accounts_import_explain_choose
import app.tandemforactual.ui.generated.resources.accounts_import_explain_group
import app.tandemforactual.ui.generated.resources.accounts_import_explain_imported
import app.tandemforactual.ui.generated.resources.accounts_import_explain_matched
import app.tandemforactual.ui.generated.resources.accounts_import_explain_may_be_another
import app.tandemforactual.ui.generated.resources.accounts_import_explain_new
import app.tandemforactual.ui.generated.resources.accounts_import_explain_no_same_amount
import app.tandemforactual.ui.generated.resources.accounts_import_explain_nothing_nearby
import app.tandemforactual.ui.generated.resources.accounts_import_explain_opposite_sign
import app.tandemforactual.ui.generated.resources.accounts_import_explain_other_amount
import app.tandemforactual.ui.generated.resources.accounts_import_explain_too_far
import app.tandemforactual.ui.generated.resources.accounts_import_likely_duplicate
import app.tandemforactual.ui.generated.resources.accounts_import_nothing_to_apply
import app.tandemforactual.ui.generated.resources.accounts_import_proven_duplicate
import app.tandemforactual.ui.generated.resources.accounts_import_row
import app.tandemforactual.ui.generated.resources.accounts_import_same_day
import app.tandemforactual.ui.generated.resources.accounts_import_summary_for_later
import app.tandemforactual.ui.generated.resources.accounts_import_summary_matched
import app.tandemforactual.ui.generated.resources.accounts_import_summary_new
import app.tandemforactual.ui.generated.resources.accounts_import_summary_skipped
import app.tandemforactual.ui.generated.resources.budget_applying
import app.tandemforactual.ui.generated.resources.session_dot_pair

/** The row's number in the file, or its place in the review when the file gave none. */
internal fun StatementReview.rowNumber(index: Int): Int {
    val row = rows.getOrNull(index)?.row ?: return index + 1
    return if (row.rowNumber > 0) row.rowNumber else index + 1
}

internal fun StatementReview.rowLabel(index: Int): UiText = uiText(Res.string.accounts_import_row, rowNumber(index))

internal fun statementActionLabel(
    review: StatementRowReview,
    action: StatementRowAction,
): UiText =
    when (action) {
        is StatementRowAction.Match -> {
            uiText(Res.string.accounts_import_action_matched)
        }

        StatementRowAction.Create -> {
            uiText(Res.string.accounts_import_action_new)
        }

        StatementRowAction.Duplicate -> {
            if (review.status == StatementRowStatus.IMPORTED) {
                uiText(Res.string.accounts_import_already_in_actual_label)
            } else {
                uiText(Res.string.accounts_import_action_duplicate)
            }
        }

        StatementRowAction.Later -> {
            uiText(Res.string.accounts_import_action_later)
        }
    }

internal fun statementDayDistance(days: Int): UiText =
    when {
        days == 0 -> uiText(Res.string.accounts_import_same_day)
        days > 0 -> pluralUiText(Res.plurals.accounts_import_days_later, days, days)
        else -> pluralUiText(Res.plurals.accounts_import_days_earlier, -days, -days)
    }

/** Why a row has the status it has, in words the review shows under it. */
internal fun StatementReview.explanation(
    review: StatementRowReview,
    money: (Long) -> String,
): UiText =
    when (review.status) {
        StatementRowStatus.MATCHED -> {
            uiText(Res.string.accounts_import_explain_matched, statementDayDistance(review.candidates.single().days))
        }

        StatementRowStatus.CHOOSE -> {
            when {
                !review.mayBeAnother -> {
                    pluralUiText(Res.plurals.accounts_import_explain_choose, review.candidates.size, review.candidates.size)
                }

                review.candidates
                    .single()
                    .transaction.amountMinor == review.row.amountMinor -> {
                    uiText(Res.string.accounts_import_explain_may_be_another)
                }

                else -> {
                    uiText(Res.string.accounts_import_explain_other_amount)
                }
            }
        }

        StatementRowStatus.GROUP -> {
            uiText(Res.string.accounts_import_explain_group)
        }

        StatementRowStatus.IMPORTED -> {
            uiText(Res.string.accounts_import_explain_imported)
        }

        StatementRowStatus.DUPLICATE -> {
            duplicateExplanation(review)
        }

        StatementRowStatus.NEW -> {
            review.reason?.let { noMatchExplanation(it, money) } ?: uiText(Res.string.accounts_import_explain_new)
        }
    }

private fun StatementReview.duplicateExplanation(review: StatementRowReview): UiText {
    val earlier = rowNumber(review.duplicateOf ?: review.index)
    return if (review.provenDuplicate) {
        uiText(Res.string.accounts_import_proven_duplicate, earlier)
    } else {
        uiText(Res.string.accounts_import_likely_duplicate, earlier)
    }
}

internal fun noMatchExplanation(
    reason: StatementNoMatchReason,
    money: (Long) -> String,
): UiText =
    when (reason) {
        is StatementNoMatchReason.OppositeSign -> {
            uiText(
                Res.string.accounts_import_explain_opposite_sign,
                money(reason.transaction.amountMinor),
                displayTransactionDate(reason.transaction.date),
            )
        }

        is StatementNoMatchReason.TooFarApart -> {
            pluralUiText(
                Res.plurals.accounts_import_explain_too_far,
                MATCH_WINDOW_DAYS,
                money(reason.transaction.amountMinor),
                statementDayDistance(reason.days),
                MATCH_WINDOW_DAYS,
            )
        }

        is StatementNoMatchReason.AlreadyImported -> {
            uiText(
                Res.string.accounts_import_explain_already_imported,
                money(reason.transaction.amountMinor),
                displayTransactionDate(reason.transaction.date),
            )
        }

        StatementNoMatchReason.NothingNearby -> {
            pluralUiText(Res.plurals.accounts_import_explain_nothing_nearby, MATCH_WINDOW_DAYS, MATCH_WINDOW_DAYS)
        }

        StatementNoMatchReason.NoSameAmount -> {
            pluralUiText(Res.plurals.accounts_import_explain_no_same_amount, MATCH_WINDOW_DAYS, MATCH_WINDOW_DAYS)
        }
    }

internal fun StatementApplySummary.description(): UiText =
    buildList {
        if (matched > 0) add(pluralUiText(Res.plurals.accounts_import_summary_matched, matched, matched))
        if (created > 0) add(pluralUiText(Res.plurals.accounts_import_summary_new, created, created))
        if (skipped > 0) add(pluralUiText(Res.plurals.accounts_import_summary_skipped, skipped, skipped))
        if (later > 0) add(pluralUiText(Res.plurals.accounts_import_summary_for_later, later, later))
    }.reduceOrNull { joined, next -> uiText(Res.string.session_dot_pair, joined, next) }
        ?: uiText(Res.string.accounts_import_nothing_to_apply)

internal fun statementApplyLabel(
    summary: StatementApplySummary,
    busy: Boolean,
): UiText =
    when {
        busy -> uiText(Res.string.budget_applying)
        summary.changes == 0 -> uiText(Res.string.accounts_import_nothing_to_apply)
        else -> pluralUiText(Res.plurals.accounts_import_apply_changes, summary.changes, summary.changes)
    }
