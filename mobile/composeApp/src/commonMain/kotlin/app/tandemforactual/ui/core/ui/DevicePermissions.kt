@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.core.platform.DeviceAccess
import app.tandemforactual.ui.core.platform.backgroundAccessReason
import app.tandemforactual.ui.core.platform.onHomeNetwork
import app.tandemforactual.ui.core.platform.rememberDeviceAccess
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.Badge
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRowBody
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.permissions_allow
import app.tandemforactual.ui.generated.resources.permissions_allow_named
import app.tandemforactual.ui.generated.resources.permissions_allowed
import app.tandemforactual.ui.generated.resources.permissions_background
import app.tandemforactual.ui.generated.resources.permissions_local_network
import app.tandemforactual.ui.generated.resources.permissions_local_network_reason
import app.tandemforactual.ui.generated.resources.permissions_not_allowed
import app.tandemforactual.ui.generated.resources.permissions_not_now
import app.tandemforactual.ui.generated.resources.permissions_not_now_named
import app.tandemforactual.ui.generated.resources.permissions_notifications
import app.tandemforactual.ui.generated.resources.permissions_notifications_reason
import app.tandemforactual.ui.generated.resources.permissions_title
import app.tandemforactual.ui.generated.resources.settings_permissions_detail
import app.tandemforactual.ui.generated.resources.settings_permissions_detail_all
import app.tandemforactual.ui.generated.resources.settings_permissions_detail_background
import app.tandemforactual.ui.generated.resources.settings_permissions_detail_local_network
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Wifi
import org.jetbrains.compose.resources.stringResource

/**
 * What applies on this device: notifications where the platform lets Tandem ask, local network only for a server on the
 * home network, and whatever keeps background sync running on time. Camera and biometrics are asked for where they're used.
 */
@Composable
internal fun rememberDevicePermissions(
    state: AppState,
    notificationsAllowed: Boolean?,
    allowNotifications: ((Boolean) -> Unit)?,
): List<DevicePermission> {
    val access = rememberDeviceAccess(onHomeNetwork(state.serverUrl) || onHomeNetwork(state.localServerUrl))
    return buildList {
        if (notificationsAllowed != null && allowNotifications != null) {
            add(
                DevicePermission(
                    "notifications",
                    Lucide.Bell,
                    Res.string.permissions_notifications,
                    Res.string.permissions_notifications_reason,
                    notificationsAllowed,
                ) { allowNotifications(true) },
            )
        }
        access.allowed[DeviceAccess.LOCAL_NETWORK]?.let { allowed ->
            add(
                DevicePermission(
                    "local-network",
                    Lucide.Wifi,
                    Res.string.permissions_local_network,
                    Res.string.permissions_local_network_reason,
                    allowed,
                ) { access.request(DeviceAccess.LOCAL_NETWORK) },
            )
        }
        access.allowed[DeviceAccess.BACKGROUND]?.let { allowed ->
            add(
                DevicePermission("background", Lucide.RefreshCw, Res.string.permissions_background, backgroundAccessReason, allowed) {
                    access.request(DeviceAccess.BACKGROUND)
                },
            )
        }
    }
}

/** Each permission with its status and an Allow button while it's off; [offerNotNow] adds a way to skip one for now. */
@Composable
internal fun DevicePermissionsCard(
    permissions: List<DevicePermission>,
    offerNotNow: Boolean,
) {
    var skipped by rememberSaveable { mutableStateOf(emptyList<String>()) }
    SectionCard(stringResource(Res.string.permissions_title)) {
        permissions.forEachIndexed { index, permission ->
            if (index > 0) DividerLine()
            DevicePermissionRow(
                permission,
                askNow = !permission.allowed && permission.id !in skipped,
                onNotNow = if (offerNotNow) ({ skipped = skipped + permission.id }) else null,
            )
        }
    }
}

@Composable
private fun DevicePermissionRow(
    permission: DevicePermission,
    askNow: Boolean,
    onNotNow: (() -> Unit)?,
) {
    val palette = tandemPalette
    val title = stringResource(permission.title)
    val allowLabel = stringResource(Res.string.permissions_allow_named, title)
    val notNowLabel = stringResource(Res.string.permissions_not_now_named, title)
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = TandemLayout.listRowMinHeight)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = TandemLayout.listRowHorizontalInset, vertical = TandemSpacing.medium),
        horizontalArrangement = Arrangement.spacedBy(TandemLayout.listRowGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(TandemLayout.listRowLeadingSize)
                .clip(RoundedCornerShape(TandemShapes.medium))
                .background(palette.raised),
            contentAlignment = Alignment.Center,
        ) {
            Icon(permission.icon, contentDescription = null, modifier = Modifier.size(TandemLayout.listRowIconSize), tint = palette.accent)
        }
        val status = stringResource(if (permission.allowed) Res.string.permissions_allowed else Res.string.permissions_not_allowed)
        ListRowBody({ Badge(status, if (permission.allowed) palette.positive else palette.warning) }) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
                Text(title, color = palette.text, fontSize = TandemTypography.compactBody, fontWeight = FontWeight.Medium)
                Text(stringResource(permission.reason), color = palette.muted, fontSize = TandemTypography.caption)
            }
        }
    }
    AnimatedReveal(askNow) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(
                    start = TandemLayout.listRowHorizontalInset,
                    end = TandemLayout.listRowHorizontalInset,
                    bottom = TandemSpacing.medium,
                ),
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            if (onNotNow != null) {
                TandemActionButton(
                    stringResource(Res.string.permissions_not_now),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.weight(1f).semantics { contentDescription = notNowLabel },
                    onClick = onNotNow,
                )
            }
            TandemActionButton(
                stringResource(Res.string.permissions_allow),
                TandemActionButtonTone.NEUTRAL,
                Modifier.weight(1f).semantics { contentDescription = allowLabel },
                onClick = permission.allow,
            )
        }
    }
}

/** What the permissions page lists on this device, in a line, for its row in Settings. */
@Composable
internal fun devicePermissionsSummary(state: AppState): String {
    val allowed = rememberDeviceAccess(onHomeNetwork(state.serverUrl) || onHomeNetwork(state.localServerUrl)).allowed
    val background = DeviceAccess.BACKGROUND in allowed
    val localNetwork = DeviceAccess.LOCAL_NETWORK in allowed
    return stringResource(
        when {
            background && localNetwork -> Res.string.settings_permissions_detail_all
            background -> Res.string.settings_permissions_detail_background
            localNetwork -> Res.string.settings_permissions_detail_local_network
            else -> Res.string.settings_permissions_detail
        },
    )
}
