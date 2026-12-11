@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.session.LocalBackupSecrets
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.formatRecoveryKey
import app.tandemforactual.ui.core.session.planning.LocalPlanningFolders
import app.tandemforactual.ui.core.session.planning.PlanningFolderKind
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.core.state.folderProblem
import app.tandemforactual.ui.core.ui.SaveRecoveryKeySheet
import app.tandemforactual.ui.core.ui.WebDavFolderSetup
import app.tandemforactual.ui.core.ui.planningSyncDetail
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.ChoiceRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_sync_backend_detail
import app.tandemforactual.ui.generated.resources.planning_sync_backend_folder_detail
import app.tandemforactual.ui.generated.resources.planning_sync_backend_folder_device
import app.tandemforactual.ui.generated.resources.planning_sync_backend_folder_device_pick
import app.tandemforactual.ui.generated.resources.planning_sync_backend_folder_icloud
import app.tandemforactual.ui.generated.resources.planning_sync_backend_folder_icloud_pick
import app.tandemforactual.ui.generated.resources.planning_sync_backend_gateway
import app.tandemforactual.ui.generated.resources.planning_sync_backend_gateway_detail
import app.tandemforactual.ui.generated.resources.planning_sync_backend_off
import app.tandemforactual.ui.generated.resources.planning_sync_backend_off_detail
import app.tandemforactual.ui.generated.resources.planning_sync_backend_title
import app.tandemforactual.ui.generated.resources.planning_sync_backend_webdav
import app.tandemforactual.ui.generated.resources.planning_sync_backend_webdav_detail
import app.tandemforactual.ui.generated.resources.planning_sync_backend_webdav_set_up
import app.tandemforactual.ui.generated.resources.planning_sync_change_folder
import app.tandemforactual.ui.generated.resources.planning_sync_change_webdav
import app.tandemforactual.ui.generated.resources.planning_sync_pick_folder_again
import app.tandemforactual.ui.generated.resources.planning_sync_set_up_webdav
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Where this device syncs planning details: off, Tandem's extension service, the WebDAV folder automatic backups use,
 * or a folder on this device where the platform offers one. Picking a folder or setting up WebDAV happens right here,
 * and a folder that stopped working says how to fix it.
 */
@Composable
internal fun PlanningSyncChoices(
    state: AppState,
    status: PlanningSyncStatus,
    keyring: PlanningKeyring,
) {
    val folders = LocalPlanningFolders.current
    val secrets = LocalBackupSecrets.current
    var settingUpWebDav by remember { mutableStateOf(false) }
    var savingKey by remember { mutableStateOf(false) }
    val choose = { backend: PlanningSyncBackend ->
        val turningOn = state.planningSyncBackend == PlanningSyncBackend.OFF && backend != PlanningSyncBackend.OFF
        state.planningSyncBackend = backend
        state.planningSyncChoices += 1
        savingKey = turningOn && !state.selectedBudgetEncrypted && !keyring.recoveryKeySaved(state.selectedBudgetId)
        if (savingKey) keyring.takeRecoveryKeyPrompt(state.selectedBudgetId)
    }
    val pickFolder =
        if (folders == null) {
            null
        } else {
            folders.picker { location, label ->
                state.planningSyncFolder = location
                state.planningSyncFolderLabel = label
                choose(PlanningSyncBackend.FOLDER)
            }
        }
    val webDavUrl = state.automaticBackup.webDavUrl
    val setUpWebDav = { settingUpWebDav = true }.takeIf { secrets != null }
    SectionCard(stringResource(Res.string.planning_sync_backend_title), stringResource(Res.string.planning_sync_backend_detail)) {
        SyncChoice(state, PlanningSyncBackend.OFF, Res.string.planning_sync_backend_off, Res.string.planning_sync_backend_off_detail) {
            choose(PlanningSyncBackend.OFF)
        }
        DividerLine()
        SyncChoice(
            state,
            PlanningSyncBackend.GATEWAY,
            Res.string.planning_sync_backend_gateway,
            Res.string.planning_sync_backend_gateway_detail,
        ) { choose(PlanningSyncBackend.GATEWAY) }
        DividerLine()
        SyncChoice(
            state,
            PlanningSyncBackend.WEBDAV,
            Res.string.planning_sync_backend_webdav,
            if (webDavUrl == null) Res.string.planning_sync_backend_webdav_set_up else Res.string.planning_sync_backend_webdav_detail,
        ) { if (webDavUrl == null) setUpWebDav?.invoke() else choose(PlanningSyncBackend.WEBDAV) }
        if (folders != null) {
            DividerLine()
            FolderChoice(state, folders.kind) {
                if (state.planningSyncFolder == null) pickFolder?.invoke() else choose(PlanningSyncBackend.FOLDER)
            }
        }
        ChangeFolderRow(state, onWebDav = setUpWebDav, onFolder = pickFolder)
    }
    FolderProblemMessage(state, status, if (state.planningSyncBackend == PlanningSyncBackend.FOLDER) pickFolder else setUpWebDav)
    WebDavFolderSetup(
        settingUpWebDav,
        state.automaticBackup,
        secrets,
        removable = false,
        onClose = { settingUpWebDav = false },
    ) { change ->
        state.automaticBackup = change(state.automaticBackup)
        choose(PlanningSyncBackend.WEBDAV)
    }
    val budgetId = state.selectedBudgetId
    val encrypted = state.selectedBudgetEncrypted
    SaveRecoveryKeySheet(
        savingKey,
        remember(budgetId, encrypted) { if (encrypted) "" else formatRecoveryKey(keyring.recoveryKey(budgetId)) },
        onSaved = {
            keyring.markRecoveryKeySaved(budgetId)
            savingKey = false
        },
        onDismiss = { savingKey = false },
    )
}

/** What stopped the chosen folder from syncing, with the step that fixes it. */
@Composable
private fun FolderProblemMessage(
    state: AppState,
    status: PlanningSyncStatus,
    fix: (() -> Unit)?,
) {
    val folder = state.planningSyncBackend == PlanningSyncBackend.FOLDER
    AnimatedReveal(status.folderProblem) {
        planningSyncDetail(status)?.let { detail ->
            InlineMessage(
                stringResource(detail),
                InlineMessageKind.WARNING,
                actionLabel =
                    stringResource(
                        if (folder) Res.string.planning_sync_pick_folder_again else Res.string.planning_sync_set_up_webdav,
                    ).takeIf { fix != null },
                onAction = fix,
            )
        }
    }
}

@Composable
private fun SyncChoice(
    state: AppState,
    backend: PlanningSyncBackend,
    title: StringResource,
    detail: StringResource,
    onClick: () -> Unit,
) {
    ChoiceRow(stringResource(title), stringResource(detail), selected = state.planningSyncBackend == backend, onClick = onClick)
}

@Composable
private fun FolderChoice(
    state: AppState,
    kind: PlanningFolderKind,
    onClick: () -> Unit,
) {
    val icloud = kind == PlanningFolderKind.ICLOUD
    val label = state.planningSyncFolderLabel
    ChoiceRow(
        stringResource(if (icloud) Res.string.planning_sync_backend_folder_icloud else Res.string.planning_sync_backend_folder_device),
        when {
            label != null -> stringResource(Res.string.planning_sync_backend_folder_detail, label)
            icloud -> stringResource(Res.string.planning_sync_backend_folder_icloud_pick)
            else -> stringResource(Res.string.planning_sync_backend_folder_device_pick)
        },
        selected = state.planningSyncBackend == PlanningSyncBackend.FOLDER,
        onClick = onClick,
    )
}

/** Changes the folder the chosen backend uses, once it has one. */
@Composable
private fun ChangeFolderRow(
    state: AppState,
    onWebDav: (() -> Unit)?,
    onFolder: (() -> Unit)?,
) {
    val webDavUrl = state.automaticBackup.webDavUrl
    val folderLabel = state.planningSyncFolderLabel
    when {
        state.planningSyncBackend == PlanningSyncBackend.WEBDAV && webDavUrl != null -> {
            DividerLine()
            ListRow(
                stringResource(Res.string.planning_sync_change_webdav),
                webDavUrl,
                leading = RowLeading.Icon(Lucide.Cloud),
                onClick = onWebDav,
            )
        }

        state.planningSyncBackend == PlanningSyncBackend.FOLDER && folderLabel != null -> {
            DividerLine()
            ListRow(
                stringResource(Res.string.planning_sync_change_folder),
                folderLabel,
                leading = RowLeading.Icon(Lucide.FolderOpen),
                onClick = onFolder,
            )
        }
    }
}
