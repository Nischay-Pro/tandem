@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.platform.LocalWatchLinking
import app.tandemforactual.ui.core.platform.usesPostQuantumTls
import app.tandemforactual.ui.core.security.DeviceAuthenticator
import app.tandemforactual.ui.core.security.LocalBackgroundBudgetKeyStore
import app.tandemforactual.ui.core.security.LocalDeviceAuthenticator
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.LocalBackupSecrets
import app.tandemforactual.ui.core.session.PlanLoss
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetsKeptForOthers
import app.tandemforactual.ui.core.session.eraseLossSummary
import app.tandemforactual.ui.core.session.finishErasing
import app.tandemforactual.ui.core.session.hasUnsentChanges
import app.tandemforactual.ui.core.session.pendingDeviceChangeNotice
import app.tandemforactual.ui.core.session.planLossForAll
import app.tandemforactual.ui.core.session.signOutAndClearLocalData
import app.tandemforactual.ui.core.session.signOutBlocker
import app.tandemforactual.ui.core.session.signOutHidesBudgets
import app.tandemforactual.ui.core.session.unsyncedPlanningRecords
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.clearErasedBudgets
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.MiddleEllipsisText
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.AnimatedErrorMessage
import app.tandemforactual.ui.design.templates.AttentionBanner
import app.tandemforactual.ui.design.templates.InfoBubble
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.plans_at_risk_locked_copy
import app.tandemforactual.ui.generated.resources.plans_at_risk_some_changes
import app.tandemforactual.ui.generated.resources.plans_at_risk_some_earlier_copy
import app.tandemforactual.ui.generated.resources.plans_at_risk_some_old_copy
import app.tandemforactual.ui.generated.resources.server_actual_password_not_saved
import app.tandemforactual.ui.generated.resources.server_back_up_first
import app.tandemforactual.ui.generated.resources.server_budgets_available
import app.tandemforactual.ui.generated.resources.server_budgets_device_can_open
import app.tandemforactual.ui.generated.resources.server_connected
import app.tandemforactual.ui.generated.resources.server_couldnt_sign_out
import app.tandemforactual.ui.generated.resources.server_device_name
import app.tandemforactual.ui.generated.resources.server_disconnected
import app.tandemforactual.ui.generated.resources.server_erase
import app.tandemforactual.ui.generated.resources.server_erase_abandoned
import app.tandemforactual.ui.generated.resources.server_erase_confirm_message
import app.tandemforactual.ui.generated.resources.server_erase_confirm_message_watches
import app.tandemforactual.ui.generated.resources.server_erase_confirm_title
import app.tandemforactual.ui.generated.resources.server_erase_other_people
import app.tandemforactual.ui.generated.resources.server_erasing
import app.tandemforactual.ui.generated.resources.server_local_address
import app.tandemforactual.ui.generated.resources.server_local_address_hint
import app.tandemforactual.ui.generated.resources.server_local_in_use
import app.tandemforactual.ui.generated.resources.server_local_not_in_use
import app.tandemforactual.ui.generated.resources.server_network_post_quantum
import app.tandemforactual.ui.generated.resources.server_network_security
import app.tandemforactual.ui.generated.resources.server_network_standard
import app.tandemforactual.ui.generated.resources.server_no_device_signed_in
import app.tandemforactual.ui.generated.resources.server_not_signed_in
import app.tandemforactual.ui.generated.resources.server_saved_sign_in
import app.tandemforactual.ui.generated.resources.server_sign_in_active
import app.tandemforactual.ui.generated.resources.server_sign_in_again
import app.tandemforactual.ui.generated.resources.server_sign_in_again_detail
import app.tandemforactual.ui.generated.resources.server_sign_in_none
import app.tandemforactual.ui.generated.resources.server_sign_in_protected
import app.tandemforactual.ui.generated.resources.server_sign_in_saved
import app.tandemforactual.ui.generated.resources.server_sign_in_until_closed
import app.tandemforactual.ui.generated.resources.server_sign_out
import app.tandemforactual.ui.generated.resources.server_sign_out_and_erase
import app.tandemforactual.ui.generated.resources.server_sign_out_and_erase_detail
import app.tandemforactual.ui.generated.resources.server_sign_out_confirm_message
import app.tandemforactual.ui.generated.resources.server_sign_out_confirm_title
import app.tandemforactual.ui.generated.resources.server_sign_out_detail
import app.tandemforactual.ui.generated.resources.server_sign_out_here
import app.tandemforactual.ui.generated.resources.server_sign_out_hides
import app.tandemforactual.ui.generated.resources.server_sign_out_locally
import app.tandemforactual.ui.generated.resources.server_sign_out_locally_confirm_message
import app.tandemforactual.ui.generated.resources.server_sign_out_locally_confirm_title
import app.tandemforactual.ui.generated.resources.server_sign_out_locally_detail
import app.tandemforactual.ui.generated.resources.server_sign_out_unlinks
import app.tandemforactual.ui.generated.resources.server_signing_out
import app.tandemforactual.ui.generated.resources.setup_cancel
import app.tandemforactual.ui.generated.resources.setup_server
import app.tandemforactual.ui.generated.resources.setup_server_url
import app.tandemforactual.ui.generated.resources.setup_try_again
import app.tandemforactual.ui.generated.resources.sync_conflict_this_device
import com.composables.icons.lucide.FolderKey
import com.composables.icons.lucide.House
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.LogIn
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Server
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ServerDeviceScreen(
    state: AppState,
    deviceName: String,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onForgetDevice: () -> Unit,
    onForgetDeviceLocally: () -> Unit,
) {
    val encryptedBudgetVault = LocalEncryptedBudgetVault.current
    val backgroundKeyStore = LocalBackgroundBudgetKeyStore.current
    val authenticator = LocalDeviceAuthenticator.current
    val backupSecrets = LocalBackupSecrets.current
    val device = mobileSession.authenticatedDevice
    val scope = rememberCoroutineScope()
    var confirmation by rememberSaveable { mutableStateOf("") }
    PageColumn {
        ServerSection(state, mobileSession, navigation)
        CustomHeadersSection(mobileSession)
        ThisDeviceSection(mobileSession, device, deviceName)
        InfoBubble(stringResource(Res.string.server_actual_password_not_saved))
        if (mobileSession.signOutError != null) {
            InfoBubble(mobileSession.signOutError?.resolve().orEmpty())
        }
        mobileSession.deviceRevocationError?.let { message ->
            AttentionBanner(
                stringResource(Res.string.server_couldnt_sign_out),
                message.resolve(),
                stringResource(Res.string.setup_try_again),
                onForgetDevice,
            )
        }
        AnimatedErrorMessage(mobileSession.credentialStorageError?.resolve())
        SignOutSection(mobileSession, device, navigation) { confirmation = it }
    }
    ServerDeviceConfirmation(
        confirmation,
        mobileSession,
        openBudgetId = state.selectedBudgetId,
        onDismiss = { confirmation = "" },
        onBackUpFirst = {
            confirmation = ""
            navigation.open(AppRoute.EXPORT)
        },
        onSignOut = {
            scope.launch {
                withContext(NonCancellable) {
                    val signedOut =
                        mobileSession.signOutAndClearLocalData {
                            eraseDeviceSecrets(encryptedBudgetVault, authenticator, backgroundKeyStore, backupSecrets)
                            state.clearErasedBudgets()
                            mobileSession.finishErasing(state.persistentSettings())
                        }
                    if (signedOut) navigation.reset(AppRoute.WELCOME)
                }
            }
        },
        onForgetDevice = onForgetDevice,
        onForgetDeviceLocally = onForgetDeviceLocally,
    )
}

/** Deletes what erasing leaves outside the cached budgets: vaults, saved budget passwords and checks, the background key and backup secrets. */
internal fun eraseDeviceSecrets(
    vault: EncryptedBudgetVault?,
    authenticator: DeviceAuthenticator?,
    keyStore: DeviceCredentialStore?,
    backupSecrets: BackupSecrets?,
) {
    vault?.deleteAll()
    authenticator?.eraseAllSecrets()
    runCatching { keyStore?.clear() }
    runCatching { backupSecrets?.passphrase?.clear() }
    runCatching { backupSecrets?.webDavPassword?.clear() }
}

/** The server address, the optional local address and whether the server answers. */
@Composable
private fun ServerSection(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    SectionCard(stringResource(Res.string.setup_server)) {
        ListRow(
            stringResource(Res.string.setup_server_url),
            trailing = stringResource(if (mobileSession.isServerReachable) Res.string.server_connected else Res.string.server_disconnected),
            leading = RowLeading.Icon(Lucide.Server),
            options =
                ListRowOptions(
                    trailingColor = if (mobileSession.isServerReachable) tandemPalette.positive else tandemPalette.negative,
                ),
            onClick = { navigation.open(AppRoute.SERVER_ADDRESS) },
            subtitleContent = { ServerAddressText(state.serverUrl) },
        )
        DividerLine()
        ListRow(
            stringResource(Res.string.server_local_address),
            stringResource(Res.string.server_local_address_hint).takeIf { mobileSession.localServerAddress.isBlank() },
            when {
                mobileSession.localServerAddress.isBlank() -> null
                mobileSession.isUsingLocalServer -> stringResource(Res.string.server_local_in_use)
                else -> stringResource(Res.string.server_local_not_in_use)
            },
            leading = RowLeading.Icon(Lucide.House),
            options =
                ListRowOptions(
                    trailingColor = if (mobileSession.isUsingLocalServer) tandemPalette.positive else tandemPalette.muted,
                ),
            onClick = { navigation.open(AppRoute.LOCAL_SERVER_ADDRESS) },
            subtitleContent = mobileSession.localServerAddress.ifBlank { null }?.let { address -> { ServerAddressText(address) } },
        )
        NetworkSecurityRow(if (mobileSession.isUsingLocalServer) mobileSession.localServerAddress else state.serverUrl)
        if (mobileSession.isAuthenticated) {
            DividerLine()
            CheckConnectionRow(mobileSession)
        }
    }
}

/** Whether requests to this server use post-quantum TLS, where the platform makes that choice. */
@Composable
private fun NetworkSecurityRow(serverUrl: String) {
    val postQuantum = usesPostQuantumTls(serverUrl).takeIf { serverUrl.isNotBlank() } ?: return
    DividerLine()
    ListRow(
        stringResource(Res.string.server_network_security),
        trailing = stringResource(if (postQuantum) Res.string.server_network_post_quantum else Res.string.server_network_standard),
        leading = RowLeading.Icon(Lucide.ShieldCheck),
    )
}

/** This device's name, the budgets it can open and how its sign-in is kept. */
@Composable
private fun ThisDeviceSection(
    mobileSession: TandemMobileSession,
    device: AuthenticatedDevice?,
    deviceName: String,
) {
    SectionCard(
        stringResource(Res.string.sync_conflict_this_device),
        when {
            device == null -> stringResource(Res.string.server_no_device_signed_in)
            else -> null
        },
    ) {
        ListRow(
            stringResource(Res.string.server_device_name),
            if (device != null) deviceName else stringResource(Res.string.server_not_signed_in),
            leading = RowLeading.Icon(Lucide.Smartphone),
        )
        DividerLine()
        ListRow(
            stringResource(Res.string.server_budgets_device_can_open),
            if (device == null) {
                stringResource(Res.string.server_not_signed_in)
            } else {
                pluralStringResource(Res.plurals.server_budgets_available, device.budgetIds.size, device.budgetIds.size)
            },
            leading = RowLeading.Icon(Lucide.FolderKey),
        )
        DividerLine()
        ListRow(
            stringResource(Res.string.server_saved_sign_in),
            if (mobileSession.isCredentialStored) {
                stringResource(Res.string.server_sign_in_protected)
            } else {
                stringResource(Res.string.server_sign_in_until_closed)
            },
            when {
                mobileSession.isCredentialStored -> stringResource(Res.string.server_sign_in_saved)
                device != null -> stringResource(Res.string.server_sign_in_active)
                else -> stringResource(Res.string.server_sign_in_none)
            },
            leading = RowLeading.Icon(Lucide.KeyRound),
        )
    }
}

/** Sign in again, sign out, or sign out and erase this device's data. */
@Composable
private fun SignOutSection(
    mobileSession: TandemMobileSession,
    device: AuthenticatedDevice?,
    navigation: AppNavigation,
    onConfirm: (String) -> Unit,
) {
    SectionCard(stringResource(Res.string.server_sign_out), stringResource(Res.string.server_sign_out_detail)) {
        when {
            device == null -> {
                ListRow(
                    stringResource(Res.string.server_sign_in_again),
                    stringResource(Res.string.server_sign_in_again_detail),
                    leading = RowLeading.Icon(Lucide.LogIn),
                    onClick = { navigation.open(AppRoute.SERVER_ADDRESS) },
                )
            }

            mobileSession.deviceRevocationError != null -> {
                ListRow(
                    stringResource(
                        if (mobileSession.isRevokingDevice) Res.string.server_signing_out else Res.string.server_sign_out_locally,
                    ),
                    stringResource(Res.string.server_sign_out_locally_detail),
                    leading = RowLeading.Icon(Lucide.LogOut),
                    options = ListRowOptions(muted = mobileSession.isRevokingDevice),
                    onClick = { if (!mobileSession.isRevokingDevice) onConfirm("local") },
                )
            }

            else -> {
                ListRow(
                    stringResource(if (mobileSession.isRevokingDevice) Res.string.server_signing_out else Res.string.server_sign_out),
                    stringResource(Res.string.server_sign_out_unlinks),
                    leading = RowLeading.Icon(Lucide.LogOut),
                    options = ListRowOptions(muted = mobileSession.isRevokingDevice),
                    onClick = { if (!mobileSession.isRevokingDevice) onConfirm("server") },
                )
            }
        }
        DividerLine()
        ListRow(
            stringResource(if (mobileSession.isSigningOut) Res.string.server_erasing else Res.string.server_sign_out_and_erase),
            stringResource(Res.string.server_sign_out_and_erase_detail),
            leading = RowLeading.Icon(Lucide.Trash2, tint = tandemPalette.negative),
            options = ListRowOptions(muted = mobileSession.isSigningOut, titleColor = tandemPalette.negative),
            onClick = { if (!mobileSession.isSigningOut) onConfirm("signout") },
        )
    }
}

/** The confirmation dialog for whichever sign-out option was chosen. */
@Composable
private fun ServerDeviceConfirmation(
    confirmation: String,
    mobileSession: TandemMobileSession,
    openBudgetId: String,
    onDismiss: () -> Unit,
    onBackUpFirst: () -> Unit,
    onSignOut: () -> Unit,
    onForgetDevice: () -> Unit,
    onForgetDeviceLocally: () -> Unit,
) {
    when (confirmation) {
        "signout" -> {
            EraseDataConfirmation(mobileSession, openBudgetId, onDismiss, onBackUpFirst, onSignOut)
        }

        "server" -> {
            DestructiveConfirmationDialog(
                title = stringResource(Res.string.server_sign_out_confirm_title),
                message = stringResource(Res.string.server_sign_out_confirm_message, pendingDeviceChangeNotice().resolve()),
                confirmLabel = stringResource(Res.string.server_sign_out),
                dismissLabel = stringResource(Res.string.setup_cancel),
                enabled = !mobileSession.isRevokingDevice,
                dismissEnabled = !mobileSession.isRevokingDevice,
                content = signOutHint(mobileSession),
                onDismissRequest = { if (!mobileSession.isRevokingDevice) onDismiss() },
                onConfirm = {
                    onDismiss()
                    onForgetDevice()
                },
            )
        }

        "local" -> {
            DestructiveConfirmationDialog(
                title = stringResource(Res.string.server_sign_out_locally_confirm_title),
                message = stringResource(Res.string.server_sign_out_locally_confirm_message, pendingDeviceChangeNotice().resolve()),
                confirmLabel = stringResource(Res.string.server_sign_out_here),
                dismissLabel = stringResource(Res.string.setup_cancel),
                content = signOutHint(mobileSession),
                onDismissRequest = onDismiss,
                onConfirm = {
                    onDismiss()
                    onForgetDeviceLocally()
                },
            )
        }
    }
}

/** Says that signing out hides the budgets, on a server that keeps people apart. */
private fun signOutHint(mobileSession: TandemMobileSession): (@Composable () -> Unit)? =
    if (mobileSession.signOutHidesBudgets) {
        { InlineMessage(stringResource(Res.string.server_sign_out_hides), InlineMessageKind.INFO) }
    } else {
        null
    }

/** Checks what erasing would lose before asking: edits that must sync first, and planning records found nowhere else. */
@Composable
private fun EraseDataConfirmation(
    mobileSession: TandemMobileSession,
    openBudgetId: String,
    onDismiss: () -> Unit,
    onBackUpFirst: () -> Unit,
    onSignOut: () -> Unit,
) {
    val check by produceState<EraseCheck?>(null) {
        value =
            EraseCheck(
                mobileSession.signOutBlocker(),
                eraseLossSummary(mobileSession.unsyncedPlanningRecords(), openBudgetId),
                mobileSession.budgetsKeptForOthers().isNotEmpty(),
                mobileSession.hasUnsentChanges(mobileSession.abandonedBudgetIds),
                mobileSession.planLossForAll(openBudgetId),
            )
    }
    val ready = check
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.server_erase_confirm_title),
        message = eraseMessage(),
        confirmLabel = stringResource(Res.string.server_erase),
        dismissLabel = stringResource(Res.string.setup_cancel),
        enabled = ready != null && ready.blocker == null && !mobileSession.isSigningOut,
        dismissEnabled = !mobileSession.isSigningOut,
        content = {
            if (ready == null) {
                TandemLoadingIndicator(Modifier.size(TandemIconSize.medium), tandemPalette.accent, TandemSpacing.xxSmall)
            }
            ready?.blocker?.let { InlineMessage(it.resolve(), InlineMessageKind.WARNING) }
            if (ready?.erasesOthers == true) {
                InlineMessage(stringResource(Res.string.server_erase_other_people), InlineMessageKind.WARNING)
            }
            if (ready?.losesAbandoned == true) {
                InlineMessage(stringResource(Res.string.server_erase_abandoned), InlineMessageKind.WARNING)
            }
            if (ready?.copies?.locked == true) {
                InlineMessage(stringResource(Res.string.plans_at_risk_locked_copy), InlineMessageKind.WARNING)
            }
            if (ready?.copies?.changes == true && ready.blocker == null) {
                InlineMessage(stringResource(Res.string.plans_at_risk_some_changes), InlineMessageKind.WARNING)
            }
            if (ready?.copies?.setAside == true) {
                InlineMessage(stringResource(Res.string.plans_at_risk_some_old_copy), InlineMessageKind.WARNING)
            }
            if (ready?.copies?.earlierCopies == true) {
                InlineMessage(stringResource(Res.string.plans_at_risk_some_earlier_copy), InlineMessageKind.WARNING)
            }
            ready?.loss?.let {
                InlineMessage(
                    it.resolve(),
                    InlineMessageKind.WARNING,
                    actionLabel = stringResource(Res.string.server_back_up_first).takeIf { openBudgetId.isNotBlank() },
                    onAction = onBackUpFirst.takeIf { openBudgetId.isNotBlank() },
                )
            }
        },
        onDismissRequest = { if (!mobileSession.isSigningOut) onDismiss() },
        onConfirm = {
            onDismiss()
            onSignOut()
        },
    )
}

/** What erasing deletes, turns off and leaves; only Android links watches of its own. */
@Composable
private fun eraseMessage(): String {
    val linksWatches = LocalWatchLinking.current?.canLink == true
    return stringResource(if (linksWatches) Res.string.server_erase_confirm_message_watches else Res.string.server_erase_confirm_message)
}

private data class EraseCheck(
    val blocker: UiText?,
    val loss: UiText?,
    val erasesOthers: Boolean,
    val losesAbandoned: Boolean,
    val copies: PlanLoss,
)

@Composable
private fun ServerAddressText(address: String) {
    MiddleEllipsisText(address, color = tandemPalette.muted, fontSize = TandemTypography.caption)
}
