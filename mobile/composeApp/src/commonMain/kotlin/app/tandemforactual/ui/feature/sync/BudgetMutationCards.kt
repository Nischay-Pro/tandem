@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SENDING_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetMutationFailureMessage
import app.tandemforactual.ui.core.session.waitsForNewerChoice
import app.tandemforactual.ui.core.ui.SyncStatusRing
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.LabelText
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sentence
import app.tandemforactual.ui.generated.resources.sync_action_required
import app.tandemforactual.ui.generated.resources.sync_change_rejected
import app.tandemforactual.ui.generated.resources.sync_eyebrow
import app.tandemforactual.ui.generated.resources.sync_mutation_reason_conflict
import app.tandemforactual.ui.generated.resources.sync_mutation_reason_figures_changed
import app.tandemforactual.ui.generated.resources.sync_mutation_reason_hidden_only
import app.tandemforactual.ui.generated.resources.sync_mutation_reason_other
import app.tandemforactual.ui.generated.resources.sync_mutation_reason_queued
import app.tandemforactual.ui.generated.resources.sync_mutation_reason_sending
import app.tandemforactual.ui.generated.resources.sync_mutation_reason_uncertain
import app.tandemforactual.ui.generated.resources.sync_rejected_title
import app.tandemforactual.ui.generated.resources.sync_replaced_message
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_check_failed
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_not_found
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_unknown
import app.tandemforactual.ui.generated.resources.sync_verify_status
import com.composables.icons.lucide.CloudAlert
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ReviewOutcomeCard(
    title: String,
    explanation: String,
    isRejected: Boolean,
) {
    val unknownTitles =
        setOf(
            stringResource(Res.string.sync_uncertain_heading_check_failed),
            stringResource(Res.string.sync_uncertain_heading_not_found),
            stringResource(Res.string.sync_uncertain_heading_unknown),
        )
    val rejectedTitle = stringResource(Res.string.sync_rejected_title)
    val unknown = !isRejected && title in unknownTitles
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
        SyncPageHeading(
            eyebrow =
                when {
                    isRejected -> stringResource(Res.string.sync_action_required)
                    unknown -> stringResource(Res.string.sync_verify_status)
                    else -> stringResource(Res.string.sync_eyebrow)
                },
            title =
                stringResource(
                    Res.string.session_sentence,
                    if (title == rejectedTitle) stringResource(Res.string.sync_change_rejected) else title,
                ),
            detail = explanation,
        )
        if (unknown) {
            SyncStatusRing(icon = Lucide.CloudAlert, color = tandemPalette.syncing, active = false, caption = null)
        }
    }
}

@Composable
internal fun BudgetMutationChangeDetails(
    title: String,
    detail: String?,
    amountChanges: List<BudgetAmountChange> = emptyList(),
    footnote: String? = null,
    month: String? = null,
) {
    SurfaceCard {
        Column(
            Modifier.fillMaxWidth().padding(TandemSpacing.large),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            if (amountChanges.isNotEmpty()) {
                month?.let { Text(it, color = tandemPalette.muted, fontSize = TandemTypography.body) }
                amountChanges.forEach { change ->
                    AmountTransitionLine(change)
                }
                if (amountChanges.any { it.hidden }) HiddenValuesNote()
                footnote?.let { InlineMessage(it, InlineMessageKind.INFO) }
            } else {
                Text(title, color = tandemPalette.text, fontSize = TandemTypography.cardTitle, fontWeight = FontWeight.SemiBold)
                detail?.let { Text(it, color = tandemPalette.muted, fontSize = TandemTypography.body) }
            }
        }
    }
}

@Composable
internal fun BudgetMutationReasonCard(
    title: String,
    explanation: String,
) {
    SurfaceCard {
        Column(
            Modifier.fillMaxWidth().padding(TandemSpacing.large),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            LabelText(title)
            Text(explanation, color = tandemPalette.text, fontSize = TandemTypography.body, lineHeight = TandemTypography.bodyLineHeight)
        }
    }
}

@Composable
internal fun budgetMutationReason(
    operation: OutboxOperationEntity,
    mutation: QueuedBudgetReorder?,
    itemName: String,
    budgetReplaced: Boolean,
    mobileSession: TandemMobileSession,
): String =
    unsettledReason(operation, mutation, mobileSession) ?: when {
        operation.mayAlreadyBeInActual() && operation.waitsForNewerChoice() -> {
            stringResource(Res.string.sync_mutation_reason_figures_changed)
        }

        operation.status == REJECTED_STATUS &&
            operation.lastErrorCode == INVALID_REQUEST_ERROR_CODE &&
            mutation?.kind == BudgetReorderKind.SET_CATEGORY_AMOUNT -> {
            stringResource(Res.string.sync_mutation_reason_hidden_only, itemName)
        }

        operation.status == REJECTED_STATUS -> {
            budgetMutationFailureMessage(operation.lastErrorCode, mutation?.kind, itemName).resolve()
        }

        operation.status == UNCERTAIN_STATUS -> {
            stringResource(Res.string.sync_mutation_reason_uncertain)
        }

        operation.status == CONFLICT_STATUS -> {
            stringResource(Res.string.sync_mutation_reason_conflict)
        }

        operation.status == QUEUED_STATUS -> {
            stringResource(if (budgetReplaced) Res.string.sync_replaced_message else Res.string.sync_mutation_reason_queued)
        }

        operation.status == SENDING_STATUS -> {
            stringResource(Res.string.sync_mutation_reason_sending)
        }

        else -> {
            stringResource(Res.string.sync_mutation_reason_other)
        }
    }

/** The reason for a rejected edit of an item Actual no longer has, or an import with an unknown status; null for any other change. */
@Composable
private fun unsettledReason(
    operation: OutboxOperationEntity,
    mutation: QueuedBudgetReorder?,
    mobileSession: TandemMobileSession,
): String? {
    val gone = goneRejection(operation, mutation, mobileSession)
    return when {
        gone != null -> {
            stringResource(gone)
        }

        operation.status == UNCERTAIN_STATUS && mutation != null && mutation.kind == BudgetReorderKind.IMPORT_STATEMENT -> {
            importCheckReason(mutation, mobileSession)
        }

        else -> {
            null
        }
    }
}

/** Refused after being sent again without anyone able to tell whether the first send arrived. */
internal fun OutboxOperationEntity.mayAlreadyBeInActual(): Boolean = status == REJECTED_STATUS && serverOperationId != null
