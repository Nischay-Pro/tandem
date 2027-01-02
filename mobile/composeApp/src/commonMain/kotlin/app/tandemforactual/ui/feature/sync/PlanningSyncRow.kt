@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.core.ui.planningSyncDetail
import app.tandemforactual.ui.design.rows.RowBadge
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_sync_folder_waiting_detail
import app.tandemforactual.ui.generated.resources.planning_sync_webdav_waiting_detail
import app.tandemforactual.ui.generated.resources.sync_center_extension_busy
import app.tandemforactual.ui.generated.resources.sync_center_extension_needs_budget_password
import app.tandemforactual.ui.generated.resources.sync_center_extension_needs_key_move
import app.tandemforactual.ui.generated.resources.sync_center_extension_needs_recovery_key
import app.tandemforactual.ui.generated.resources.sync_center_extension_no_access
import app.tandemforactual.ui.generated.resources.sync_center_extension_off
import app.tandemforactual.ui.generated.resources.sync_center_extension_off_detail
import app.tandemforactual.ui.generated.resources.sync_center_extension_sign_in_expired
import app.tandemforactual.ui.generated.resources.sync_center_extension_storage_full
import app.tandemforactual.ui.generated.resources.sync_center_extension_synced
import app.tandemforactual.ui.generated.resources.sync_center_extension_turned_off
import app.tandemforactual.ui.generated.resources.sync_center_extension_turned_off_detail
import app.tandemforactual.ui.generated.resources.sync_center_extension_waiting
import app.tandemforactual.ui.generated.resources.sync_center_extension_waiting_folder
import app.tandemforactual.ui.generated.resources.sync_center_extension_waiting_webdav
import app.tandemforactual.ui.generated.resources.sync_center_folder_access_lost
import app.tandemforactual.ui.generated.resources.sync_center_folder_full
import app.tandemforactual.ui.generated.resources.sync_center_folder_missing
import app.tandemforactual.ui.generated.resources.sync_center_folder_rejected
import app.tandemforactual.ui.generated.resources.sync_needs_attention
import app.tandemforactual.ui.generated.resources.sync_synced
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The extension sync row's title for [status]. */
internal fun planningSyncRowTitle(
    status: PlanningSyncStatus,
    backend: PlanningSyncBackend,
): StringResource {
    val folderAccessLost = status == PlanningSyncStatus.FOLDER_ACCESS_LOST
    return when (status) {
        PlanningSyncStatus.OFF -> planningSyncOffTitle(backend)
        PlanningSyncStatus.SYNCED -> Res.string.sync_center_extension_synced
        PlanningSyncStatus.WAITING -> planningSyncWaitingTitle(backend)
        PlanningSyncStatus.SIGN_IN_EXPIRED -> Res.string.sync_center_extension_sign_in_expired
        PlanningSyncStatus.NO_ACCESS -> Res.string.sync_center_extension_no_access
        PlanningSyncStatus.BUSY -> Res.string.sync_center_extension_busy
        PlanningSyncStatus.STORAGE_FULL -> Res.string.sync_center_extension_storage_full
        PlanningSyncStatus.FOLDER_FULL -> Res.string.sync_center_folder_full
        PlanningSyncStatus.NEEDS_RECOVERY_KEY -> Res.string.sync_center_extension_needs_recovery_key
        PlanningSyncStatus.NEEDS_BUDGET_PASSWORD -> Res.string.sync_center_extension_needs_budget_password
        PlanningSyncStatus.NEEDS_KEY_MOVE -> Res.string.sync_center_extension_needs_key_move
        PlanningSyncStatus.FOLDER_REJECTED -> Res.string.sync_center_folder_rejected
        PlanningSyncStatus.FOLDER_ACCESS_LOST, PlanningSyncStatus.FOLDER_MISSING -> planningSyncFolderProblemTitle(folderAccessLost)
    }
}

private fun planningSyncFolderProblemTitle(accessLost: Boolean): StringResource =
    if (accessLost) {
        Res.string.sync_center_folder_access_lost
    } else {
        Res.string.sync_center_folder_missing
    }

/** Synced, nothing for off, or needs attention for anything else. */
@Composable
internal fun planningSyncBadge(status: PlanningSyncStatus): RowBadge? =
    when (status) {
        PlanningSyncStatus.SYNCED -> RowBadge(null, tandemPalette.positive, stringResource(Res.string.sync_synced))
        PlanningSyncStatus.OFF -> null
        else -> RowBadge(null, tandemPalette.warning, stringResource(Res.string.sync_needs_attention))
    }

private fun planningSyncOffTitle(backend: PlanningSyncBackend): StringResource =
    if (backend == PlanningSyncBackend.OFF) Res.string.sync_center_extension_turned_off else Res.string.sync_center_extension_off

private fun planningSyncWaitingTitle(backend: PlanningSyncBackend): StringResource =
    when (backend) {
        PlanningSyncBackend.WEBDAV -> Res.string.sync_center_extension_waiting_webdav
        PlanningSyncBackend.FOLDER -> Res.string.sync_center_extension_waiting_folder
        else -> Res.string.sync_center_extension_waiting
    }

/** What the planning sync row adds under its status, which depends on the backend this device chose. */
internal fun planningSyncRowDetail(
    status: PlanningSyncStatus,
    backend: PlanningSyncBackend,
): StringResource? =
    when {
        status == PlanningSyncStatus.OFF && backend == PlanningSyncBackend.OFF -> Res.string.sync_center_extension_turned_off_detail
        status == PlanningSyncStatus.OFF -> Res.string.sync_center_extension_off_detail
        status == PlanningSyncStatus.WAITING && backend == PlanningSyncBackend.WEBDAV -> Res.string.planning_sync_webdav_waiting_detail
        status == PlanningSyncStatus.WAITING && backend == PlanningSyncBackend.FOLDER -> Res.string.planning_sync_folder_waiting_detail
        else -> planningSyncDetail(status)
    }
