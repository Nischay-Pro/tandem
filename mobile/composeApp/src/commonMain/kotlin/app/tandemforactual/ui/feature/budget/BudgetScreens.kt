@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.queued.heldAfterHold
import app.tandemforactual.data.queued.leftOutWhileHeld
import app.tandemforactual.ui.core.BUDGET_MUTATION_RECORD
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.templates.AttentionBanner
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_conflict_choose_version
import app.tandemforactual.ui.generated.resources.budget_conflict_review_count
import app.tandemforactual.ui.generated.resources.budget_rejected_changes
import app.tandemforactual.ui.generated.resources.budget_status_unknown_amounts
import app.tandemforactual.ui.generated.resources.budget_status_unknown_detail
import app.tandemforactual.ui.generated.resources.menu_needs_review
import app.tandemforactual.ui.generated.resources.sync_check_status
import app.tandemforactual.ui.generated.resources.sync_rejected_title
import app.tandemforactual.ui.generated.resources.sync_review
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_unknown
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private fun unknownStatusDetail(writes: List<OutboxOperationEntity>): StringResource =
    if (writes.any { leftOutWhileHeld(it.action) }) Res.string.budget_status_unknown_amounts else Res.string.budget_status_unknown_detail

internal fun LazyListScope.budgetPendingChangeBannerItems(
    state: AppState,
    navigation: AppNavigation,
    pendingWrites: List<OutboxOperationEntity>,
) {
    val reviewableWrites = pendingWrites.filter { it.recordType in setOf("transaction", BUDGET_MUTATION_RECORD) }
    val conflictCount = reviewableWrites.count { it.status == CONFLICT_STATUS }
    val rejectedWrites = reviewableWrites.filter { it.status == REJECTED_STATUS }
    val uncertainWrites = reviewableWrites.filter { it.status == UNCERTAIN_STATUS }

    if (conflictCount > 0) {
        item(key = "budget-conflict-alert") {
            AnimatedReveal(visible = true) {
                AttentionBanner(
                    stringResource(Res.string.menu_needs_review),
                    if (conflictCount == 1) {
                        stringResource(Res.string.budget_conflict_choose_version)
                    } else {
                        pluralStringResource(Res.plurals.budget_conflict_review_count, conflictCount, conflictCount)
                    },
                    stringResource(Res.string.sync_review),
                ) {
                    state.selectedConflictOperationId = ""
                    navigation.open(AppRoute.CONFLICT_INBOX)
                }
            }
        }
    }
    if (rejectedWrites.isNotEmpty()) {
        item(key = "budget-rejected-alert") {
            AnimatedReveal(visible = true) {
                AttentionBanner(
                    stringResource(Res.string.sync_rejected_title),
                    pluralStringResource(Res.plurals.budget_rejected_changes, rejectedWrites.size, rejectedWrites.size),
                    stringResource(Res.string.sync_review),
                ) {
                    state.selectedConflictOperationId = rejectedWrites.firstOrNull()?.operationId.orEmpty()
                    navigation.open(AppRoute.UNCERTAIN_WRITE)
                }
            }
        }
    }
    if (uncertainWrites.isNotEmpty()) {
        item(key = "budget-status-unknown-alert") {
            AnimatedReveal(visible = true) {
                AttentionBanner(
                    stringResource(Res.string.sync_uncertain_heading_unknown),
                    stringResource(unknownStatusDetail(uncertainWrites)),
                    stringResource(Res.string.sync_check_status),
                ) {
                    state.selectedConflictOperationId = uncertainWrites.firstOrNull()?.operationId.orEmpty()
                    navigation.open(AppRoute.UNCERTAIN_WRITE)
                }
            }
        }
    }
}

internal fun suggestedHoldAmount(readyToAssignMinor: Long): Long = readyToAssignMinor.coerceAtLeast(0)

/** What holding [amountMinor] adds to the hold: no more than To budget has, and nothing when it has none, as in Actual. */
internal fun holdableAmount(
    amountMinor: Long,
    readyToAssignMinor: Long,
): Long = heldAfterHold(readyToAssignMinor, held = 0L, amountMinor)

/** Scroll movement between two list positions in pixels; a change of item counts as a full threshold in that direction. */
internal fun scrollStep(
    previous: Pair<Int, Int>,
    current: Pair<Int, Int>,
    thresholdPx: Float,
): Float =
    when {
        current.first > previous.first -> thresholdPx
        current.first < previous.first -> -thresholdPx
        else -> (current.second - previous.second).toFloat()
    }

/**
 * Floating actions slide away after a deliberate scroll forward so they don't cover amounts, and come back only at the
 * top or once the list's end, padded clear of them, is reached. Coming back mid-list would cover the amounts again.
 */
internal fun floatingActionsHidden(
    hidden: Boolean,
    travel: Float,
    current: Pair<Int, Int>,
    thresholdPx: Float,
    atEnd: Boolean,
): Boolean =
    when {
        current.first == 0 && current.second < thresholdPx -> false
        atEnd -> false
        travel >= thresholdPx -> true
        else -> hidden
    }
