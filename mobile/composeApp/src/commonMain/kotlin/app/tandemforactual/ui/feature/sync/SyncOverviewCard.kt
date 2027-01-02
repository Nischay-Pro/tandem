@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.core.format.formatMomentAtEpochMilliseconds
import app.tandemforactual.ui.core.format.syncMomentFormatTemplates
import app.tandemforactual.ui.core.session.SyncRecovery
import app.tandemforactual.ui.core.session.UnsentRead
import app.tandemforactual.ui.core.session.syncRecovery
import app.tandemforactual.ui.core.ui.SyncStatusRing
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_center_not_synced_yet
import app.tandemforactual.ui.generated.resources.sync_conflict_checking
import app.tandemforactual.ui.generated.resources.sync_error_what_went_wrong
import app.tandemforactual.ui.generated.resources.sync_last_synced_at
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_now
import app.tandemforactual.ui.generated.resources.sync_pending_detail_replaced
import app.tandemforactual.ui.generated.resources.sync_pending_unreadable
import app.tandemforactual.ui.generated.resources.sync_saved_on_this_device
import app.tandemforactual.ui.generated.resources.sync_status_error_nothing_waiting
import app.tandemforactual.ui.generated.resources.sync_status_error_title
import app.tandemforactual.ui.generated.resources.sync_status_error_waiting
import app.tandemforactual.ui.generated.resources.sync_status_error_waiting_plans
import app.tandemforactual.ui.generated.resources.sync_status_heading
import app.tandemforactual.ui.generated.resources.sync_status_offline_nothing_waiting
import app.tandemforactual.ui.generated.resources.sync_status_offline_title
import app.tandemforactual.ui.generated.resources.sync_status_offline_waiting
import app.tandemforactual.ui.generated.resources.sync_status_ready_title
import app.tandemforactual.ui.generated.resources.sync_status_review_detail
import app.tandemforactual.ui.generated.resources.sync_status_saved_detail
import app.tandemforactual.ui.generated.resources.sync_status_syncing_detail
import app.tandemforactual.ui.generated.resources.sync_status_syncing_title
import app.tandemforactual.ui.generated.resources.sync_status_unreachable_actual_title
import app.tandemforactual.ui.generated.resources.sync_status_unreachable_title
import app.tandemforactual.ui.generated.resources.sync_status_up_to_date_detail
import app.tandemforactual.ui.generated.resources.sync_status_up_to_date_title
import app.tandemforactual.ui.generated.resources.sync_status_waiting_detail
import app.tandemforactual.ui.generated.resources.sync_summary_pending
import app.tandemforactual.ui.generated.resources.sync_summary_pending_detail
import app.tandemforactual.ui.generated.resources.sync_summary_pending_none
import app.tandemforactual.ui.generated.resources.sync_summary_review_detail
import app.tandemforactual.ui.generated.resources.sync_summary_review_none
import app.tandemforactual.ui.generated.resources.sync_sync_changes
import app.tandemforactual.ui.generated.resources.sync_syncing
import app.tandemforactual.ui.generated.resources.sync_try_again
import app.tandemforactual.ui.generated.resources.sync_try_connecting_again
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.CloudAlert
import com.composables.icons.lucide.CloudCheck
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.CloudSync
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.TriangleAlert
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Sync status heading and ring, error details, pending and review counts, and the main sync button. */
@Composable
internal fun SyncOverviewCard(
    budgetName: String,
    sample: Boolean,
    attentionCount: Int,
    waitingCount: Int,
    isSyncing: Boolean,
    connection: SyncConnection,
    syncError: String?,
    syncRecovery: SyncRecovery,
    onRecover: () -> Unit,
    lastSyncedAtEpochMs: Long?,
    nowEpochMilliseconds: Long,
    onSyncNow: (() -> Unit)?,
    onPendingClick: () -> Unit,
    onReviewClick: () -> Unit,
    /** Unless [UnsentRead.DONE], a [waitingCount] of 0 can't say there is none. */
    unsentRead: UnsentRead = UnsentRead.DONE,
) {
    val momentTemplates = syncMomentFormatTemplates()
    val status =
        if (sample) {
            sampleStatusPresentation()
        } else {
            val upToDateSince = lastSyncedAtEpochMs.takeIf { unsentRead == UnsentRead.DONE }
            syncStatusPresentation(isSyncing, connection, syncError, attentionCount, waitingCount, upToDateSince)
        }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.large)) {
        SyncPageHeading(
            eyebrow = budgetName,
            title = stringResource(Res.string.sync_status_heading, status.title),
            detail = status.detail,
        )
        SyncStatusRing(
            icon = status.icon,
            color = status.color,
            active = isSyncing,
            caption =
                lastSyncedAtEpochMs?.let {
                    stringResource(
                        Res.string.sync_last_synced_at,
                        formatMomentAtEpochMilliseconds(it, nowEpochMilliseconds, momentTemplates),
                    )
                } ?: stringResource(Res.string.sync_center_not_synced_yet),
        )
        if (syncError != null) {
            SyncErrorDetails(syncError, status.color)
        }
        SyncSummaryCard(
            waitingCount.takeIf { it > 0 || unsentRead == UnsentRead.DONE },
            unsentRead == UnsentRead.FAILED,
            attentionCount,
            onPendingClick,
            onReviewClick,
        )
        if (sample) return@Column
        val cannotSync = syncError != null || (connection.budgetReplaced && connection.serverReachable)
        val recovers = cannotSync && !isSyncing && syncRecovery != SyncRecovery.RETRY
        TandemActionButton(
            syncButtonLabel(isSyncing, recovers, syncRecovery, connection, syncError != null, waitingCount),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            enabled = recovers || onSyncNow != null,
            loading = isSyncing,
            onClick = { if (recovers) onRecover() else onSyncNow?.invoke() },
        )
    }
}

/** The main button's words: what tapping it will do now. */
@Composable
private fun syncButtonLabel(
    isSyncing: Boolean,
    recovers: Boolean,
    syncRecovery: SyncRecovery,
    connection: SyncConnection,
    failed: Boolean,
    waitingCount: Int,
): String =
    when {
        isSyncing -> stringResource(Res.string.sync_syncing)
        recovers -> stringResource(syncRecovery.label)
        !connection.serverReachable -> stringResource(Res.string.sync_try_connecting_again)
        failed -> stringResource(Res.string.sync_try_again)
        waitingCount > 0 -> pluralStringResource(Res.plurals.sync_sync_changes, waitingCount, waitingCount)
        else -> stringResource(Res.string.sync_now)
    }

/** Whether the server answered and has the open budget, whether the device has any network, and the server's host for naming it. */
internal data class SyncConnection(
    val serverReachable: Boolean,
    val deviceOnline: Boolean? = null,
    val serverHost: String? = null,
    val budgetReplaced: Boolean = false,
    /** Everything waiting is a plan, so it is named as one. */
    val onlyPlansWaiting: Boolean = false,
)

@Composable
private fun unreachableTitle(connection: SyncConnection): String =
    when {
        connection.deviceOnline == false -> stringResource(Res.string.sync_status_offline_title)
        connection.serverHost.isNullOrBlank() -> stringResource(Res.string.sync_status_unreachable_actual_title)
        else -> stringResource(Res.string.sync_status_unreachable_title, connection.serverHost)
    }

@Composable
private fun sampleStatusPresentation(): SyncStatusPresentation =
    SyncStatusPresentation(
        title = stringResource(Res.string.sync_saved_on_this_device),
        detail = null,
        icon = Lucide.Smartphone,
        color = tandemPalette.accent,
    )

@Composable
private fun syncStatusPresentation(
    isSyncing: Boolean,
    connection: SyncConnection,
    syncError: String?,
    attentionCount: Int,
    waitingCount: Int,
    lastSyncedAtEpochMs: Long?,
): SyncStatusPresentation {
    val palette = tandemPalette
    return syncProblemPresentation(isSyncing, connection, syncError, waitingCount) ?: when {
        attentionCount > 0 -> {
            SyncStatusPresentation(
                title = stringResource(Res.string.sync_needs_review),
                detail = pluralStringResource(Res.plurals.sync_status_review_detail, attentionCount, attentionCount),
                icon = Lucide.CircleAlert,
                color = palette.warning,
            )
        }

        connection.budgetReplaced -> {
            SyncStatusPresentation(
                title = stringResource(Res.string.sync_saved_on_this_device),
                detail =
                    when (waitingCount) {
                        0 -> stringResource(Res.string.sync_status_saved_detail)
                        else -> pluralStringResource(Res.plurals.sync_pending_detail_replaced, waitingCount, waitingCount)
                    },
                icon = Lucide.CloudAlert,
                color = palette.warning,
            )
        }

        waitingCount > 0 -> {
            SyncStatusPresentation(
                title = stringResource(Res.string.sync_status_ready_title),
                detail = pluralStringResource(Res.plurals.sync_status_waiting_detail, waitingCount, waitingCount),
                icon = Lucide.CloudSync,
                color = palette.syncing,
            )
        }

        lastSyncedAtEpochMs != null -> {
            SyncStatusPresentation(
                title = stringResource(Res.string.sync_status_up_to_date_title),
                detail = stringResource(Res.string.sync_status_up_to_date_detail),
                icon = Lucide.CloudCheck,
                color = palette.positive,
            )
        }

        else -> {
            SyncStatusPresentation(
                title = stringResource(Res.string.sync_status_ready_title),
                detail = stringResource(Res.string.sync_status_saved_detail),
                icon = Lucide.Cloud,
                color = palette.accent,
            )
        }
    }
}

/** The status while syncing, unable to reach the server or after a failed sync; null otherwise. */
@Composable
private fun syncProblemPresentation(
    isSyncing: Boolean,
    connection: SyncConnection,
    syncError: String?,
    waitingCount: Int,
): SyncStatusPresentation? {
    val palette = tandemPalette
    return when {
        isSyncing -> {
            SyncStatusPresentation(
                title = stringResource(Res.string.sync_status_syncing_title),
                detail = stringResource(Res.string.sync_status_syncing_detail),
                icon = Lucide.CloudSync,
                color = palette.syncing,
            )
        }

        !connection.serverReachable -> {
            SyncStatusPresentation(
                title = unreachableTitle(connection),
                detail =
                    when {
                        waitingCount == 0 -> {
                            stringResource(Res.string.sync_status_offline_nothing_waiting)
                        }

                        connection.budgetReplaced -> {
                            pluralStringResource(Res.plurals.sync_pending_detail_replaced, waitingCount, waitingCount)
                        }

                        else -> {
                            pluralStringResource(Res.plurals.sync_status_offline_waiting, waitingCount, waitingCount)
                        }
                    },
                icon = Lucide.CloudOff,
                color = palette.warning,
            )
        }

        syncError != null -> {
            SyncStatusPresentation(
                title = stringResource(Res.string.sync_status_error_title),
                detail =
                    when (waitingCount) {
                        0 -> {
                            stringResource(Res.string.sync_status_error_nothing_waiting)
                        }

                        else -> {
                            val waiting =
                                if (connection.onlyPlansWaiting) {
                                    Res.plurals.sync_status_error_waiting_plans
                                } else {
                                    Res.plurals.sync_status_error_waiting
                                }
                            pluralStringResource(waiting, waitingCount, waitingCount)
                        }
                    },
                icon = Lucide.CloudAlert,
                color = palette.negative,
            )
        }

        else -> {
            null
        }
    }
}

/** Card with the full sync error message. */
@Composable
private fun SyncErrorDetails(
    syncError: String,
    color: androidx.compose.ui.graphics.Color,
) {
    val palette = tandemPalette
    SurfaceCard {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            Icon(Lucide.CircleAlert, contentDescription = null, modifier = Modifier.size(TandemIconSize.large), tint = color)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
                Text(
                    stringResource(Res.string.sync_error_what_went_wrong),
                    color = palette.text,
                    fontSize = TandemTypography.body,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    syncError,
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                    lineHeight = TandemTypography.compactLineHeight,
                )
            }
        }
    }
}

/** Pending changes and needs-review rows with their counts. */
@Composable
private fun SyncSummaryCard(
    waitingCount: Int?,
    unreadable: Boolean,
    attentionCount: Int,
    onPendingClick: () -> Unit,
    onReviewClick: () -> Unit,
) {
    val palette = tandemPalette
    SurfaceCard {
        SyncSummaryRow(
            icon = Lucide.RefreshCw,
            color = palette.syncing,
            title = stringResource(Res.string.sync_summary_pending),
            detail =
                when (waitingCount) {
                    null -> stringResource(if (unreadable) Res.string.sync_pending_unreadable else Res.string.sync_conflict_checking)
                    0 -> stringResource(Res.string.sync_summary_pending_none)
                    else -> pluralStringResource(Res.plurals.sync_summary_pending_detail, waitingCount, waitingCount)
                },
            count = waitingCount,
            onClick = onPendingClick,
        )
        DividerLine()
        SyncSummaryRow(
            icon = Lucide.TriangleAlert,
            color = palette.warning,
            title = stringResource(Res.string.sync_needs_review),
            detail =
                when (attentionCount) {
                    0 -> stringResource(Res.string.sync_summary_review_none)
                    else -> pluralStringResource(Res.plurals.sync_summary_review_detail, attentionCount, attentionCount)
                },
            count = attentionCount,
            onClick = onReviewClick.takeIf { attentionCount > 0 },
        )
    }
}

@Composable
private fun SyncSummaryRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: androidx.compose.ui.graphics.Color,
    title: String,
    detail: String,
    count: Int?,
    onClick: (() -> Unit)?,
) {
    val palette = tandemPalette
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(TandemIconSize.large),
            tint = if ((count ?: 0) > 0) color else palette.muted,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            Text(title, color = palette.text, fontSize = TandemTypography.body, fontWeight = FontWeight.SemiBold)
            Text(detail, color = palette.muted, fontSize = TandemTypography.caption)
        }
        if (count != null) {
            Text(
                count.toString(),
                color = if (count > 0) color else palette.muted,
                fontSize = TandemTypography.body,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (onClick != null) {
            Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.muted)
        }
    }
}

private data class SyncStatusPresentation(
    val title: String,
    val detail: String?,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val color: androidx.compose.ui.graphics.Color,
)
