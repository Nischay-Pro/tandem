@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.ConflictResolutionFeedback
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.maskedSignedCurrency
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.ui.SyncStatusRing
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_back_to_sync_center
import app.tandemforactual.ui.generated.resources.sync_check_again
import app.tandemforactual.ui.generated.resources.sync_conflict_actual_changed_again
import app.tandemforactual.ui.generated.resources.sync_conflict_changed_both_detail
import app.tandemforactual.ui.generated.resources.sync_conflict_changes_to_review
import app.tandemforactual.ui.generated.resources.sync_conflict_checking_latest
import app.tandemforactual.ui.generated.resources.sync_conflict_choice_saved
import app.tandemforactual.ui.generated.resources.sync_conflict_choose_title
import app.tandemforactual.ui.generated.resources.sync_conflict_comparison_collapsed
import app.tandemforactual.ui.generated.resources.sync_conflict_comparison_expanded
import app.tandemforactual.ui.generated.resources.sync_conflict_comparison_hide
import app.tandemforactual.ui.generated.resources.sync_conflict_comparison_show
import app.tandemforactual.ui.generated.resources.sync_conflict_comparison_title
import app.tandemforactual.ui.generated.resources.sync_conflict_deleted_in_actual_detail
import app.tandemforactual.ui.generated.resources.sync_conflict_next_up
import app.tandemforactual.ui.generated.resources.sync_conflict_no_actual_version
import app.tandemforactual.ui.generated.resources.sync_conflict_none_need_review
import app.tandemforactual.ui.generated.resources.sync_conflict_nothing_to_review
import app.tandemforactual.ui.generated.resources.sync_conflict_position
import app.tandemforactual.ui.generated.resources.sync_conflict_remaining
import app.tandemforactual.ui.generated.resources.sync_conflict_review_latest
import app.tandemforactual.ui.generated.resources.sync_conflict_review_latest_detail
import app.tandemforactual.ui.generated.resources.sync_conflict_review_next
import app.tandemforactual.ui.generated.resources.sync_conflict_showing_cached
import app.tandemforactual.ui.generated.resources.sync_eyebrow
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_transaction_fallback
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.StepForward
import com.composables.icons.lucide.TriangleAlert
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Confirmation shown after a conflict is resolved, with a link to the next open conflict. */
@Composable
internal fun ConflictChoiceSaved(
    openConflicts: List<OutboxOperationEntity>,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveTransactions: List<TransactionItem>,
) {
    val nextConflict = openConflicts.firstOrNull()
    val feedback =
        mobileSession.conflicts.conflictResolutionFeedback
            ?.takeIf { it.operationId == state.selectedConflictOperationId }
    val copy = conflictDoneCopy(feedback, openConflicts.size)
    SyncPageHeading(eyebrow = stringResource(Res.string.sync_eyebrow), title = copy.title, detail = null)
    SyncStatusRing(
        icon = if (copy.saved || nextConflict == null) Lucide.Check else Lucide.TriangleAlert,
        color = if (copy.saved || nextConflict == null) tandemPalette.positive else tandemPalette.warning,
        active = false,
        caption = null,
    )
    BodyText(copy.body)
    if (nextConflict != null) {
        val nextTitle =
            conflictPayeeTitle(nextConflict, liveTransactions, mobileSession)?.let(state.conflictPrivacy::name)
                ?: stringResource(Res.string.sync_transaction_fallback)
        SurfaceCard {
            ListRow(stringResource(Res.string.sync_conflict_next_up), nextTitle, leading = RowLeading.Icon(Lucide.StepForward), onClick = {
                state.selectedConflictOperationId =
                    nextConflict.operationId
            })
        }
        TandemActionButton(
            stringResource(Res.string.sync_conflict_review_next),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
        ) { state.selectedConflictOperationId = nextConflict.operationId }
    } else {
        TandemActionButton(
            stringResource(Res.string.sync_back_to_sync_center),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
        ) { navigation.open(AppRoute.SYNC_CENTER) }
    }
}

internal data class ConflictDoneCopy(
    val title: String,
    val body: String,
    val saved: Boolean,
)

/** What to say once the selected conflict is no longer open: a saved choice only when one was actually saved. */
@Composable
internal fun conflictDoneCopy(
    feedback: ConflictResolutionFeedback?,
    openConflicts: Int,
): ConflictDoneCopy {
    val remaining =
        when (openConflicts) {
            0 -> null
            else -> pluralStringResource(Res.plurals.sync_conflict_remaining, openConflicts, formatInteger(openConflicts))
        }
    val message = feedback?.message?.resolve()
    if (feedback?.saved == true) {
        return ConflictDoneCopy(
            stringResource(Res.string.sync_conflict_choice_saved),
            listOfNotNull(message, remaining).joinToString(" "),
            saved = true,
        )
    }
    return ConflictDoneCopy(
        title =
            stringResource(
                if (remaining == null) Res.string.sync_conflict_nothing_to_review else Res.string.sync_conflict_changes_to_review,
            ),
        body = message ?: remaining ?: stringResource(Res.string.sync_conflict_none_need_review),
        saved = false,
    )
}

/** Heading with the conflict's position and the transaction details as edited on this device. */
@Composable
internal fun ConflictReviewSummary(
    operation: OutboxOperationEntity,
    deviceVersion: JsonObject?,
    userEditedFields: Set<String>?,
    actualDeleted: Boolean,
    openConflicts: List<OutboxOperationEntity>,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val position = openConflicts.indexOfFirst { it.operationId == operation.operationId } + 1
    SyncPageHeading(
        eyebrow =
            if (position > 0 && openConflicts.size > 1) {
                stringResource(Res.string.sync_conflict_position, position, openConflicts.size)
            } else {
                stringResource(Res.string.sync_needs_review)
            },
        title = stringResource(Res.string.sync_conflict_choose_title),
        detail =
            stringResource(
                if (actualDeleted) Res.string.sync_conflict_deleted_in_actual_detail else Res.string.sync_conflict_changed_both_detail,
            ),
    )
    val privacy = state.conflictPrivacy
    TransactionDetailsCard(
        rows =
            transactionDetailRows(
                current = deviceVersion,
                previous =
                    operation.baseSnapshotJson?.let {
                        runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull()
                    },
                editedFields = userEditedFields.orEmpty(),
                payeeName = { id -> mobileSession.storedPayeeRecords.shownName(id, privacy) },
                accountName = { id -> mobileSession.accountRecords.shownName(id, privacy) },
                categoryName = { id -> mobileSession.categoryRecords.shownName(id, privacy) },
                formatAmount = state::maskedSignedCurrency,
                note = privacy::note,
            ),
    )
}

/** Whether the Actual version is confirmed, cached or missing, and a note when Actual changed again. */
@Composable
internal fun ConflictReviewStatus(
    serverConfirmed: Boolean,
    hasActualVersion: Boolean,
    showRevisionNote: Boolean,
    reviewRevisionChanged: Boolean,
    latestRevision: String?,
    mobileSession: TandemMobileSession,
    onCheckAgain: () -> Unit,
    onReviewLatest: () -> Unit,
) {
    when {
        mobileSession.isSyncing -> {
            InlineMessage(stringResource(Res.string.sync_conflict_checking_latest), InlineMessageKind.INFO)
        }

        serverConfirmed -> {}

        hasActualVersion -> {
            InlineMessage(stringResource(Res.string.sync_conflict_showing_cached), InlineMessageKind.INFO)
        }

        else -> {
            InlineMessage(stringResource(Res.string.sync_conflict_no_actual_version), InlineMessageKind.INFO)
            TandemActionButton(
                stringResource(Res.string.sync_check_again),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                enabled = !mobileSession.isSavingTransaction,
                onClick = onCheckAgain,
            )
        }
    }
    if (showRevisionNote) {
        ConflictNote(
            icon = Lucide.TriangleAlert,
            title = stringResource(Res.string.sync_conflict_actual_changed_again),
            detail = stringResource(Res.string.sync_conflict_review_latest_detail),
        )
        if (reviewRevisionChanged) {
            TandemActionButton(
                stringResource(Res.string.sync_conflict_review_latest),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                enabled = !latestRevision.isNullOrBlank(),
            ) {
                mobileSession.conflicts.clearConflictResolutionFeedback()
                onReviewLatest()
            }
        }
    }
}

/** "What changed?" toggle that expands the field-by-field comparison table. */
@Composable
internal fun ConflictComparisonToggle(
    operationId: String,
    comparisons: List<ConflictFieldComparison>,
    actualLabel: String,
) {
    var showComparison by rememberSaveable(operationId) { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        if (showComparison) 90f else 0f,
        tandemMotionSpec(tandemReduceMotion, TandemMotion.CONTROL_MILLIS),
        label = "conflict-compare-chevron",
    )
    val comparisonActionLabel =
        stringResource(
            if (showComparison) Res.string.sync_conflict_comparison_hide else Res.string.sync_conflict_comparison_show,
        )
    val comparisonStateDescription =
        stringResource(
            if (showComparison) Res.string.sync_conflict_comparison_expanded else Res.string.sync_conflict_comparison_collapsed,
        )
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.medium))
            .clickable(role = Role.Button, onClickLabel = comparisonActionLabel) { showComparison = !showComparison }
            .semantics { stateDescription = comparisonStateDescription }
            .padding(vertical = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.sync_conflict_comparison_title),
            Modifier.weight(1f),
            color = tandemPalette.accent,
            fontSize = TandemTypography.body,
            fontWeight = FontWeight.SemiBold,
        )
        Icon(
            Lucide.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(TandemIconSize.medium).graphicsLayer { rotationZ = chevronRotation },
            tint = tandemPalette.accent,
        )
    }
    AnimatedReveal(visible = showComparison) {
        ConflictCompareTable(comparisons, actualLabel)
    }
}
