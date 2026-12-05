@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.ui.DevicePermission
import app.tandemforactual.ui.core.ui.DevicePermissionsCard
import app.tandemforactual.ui.design.templates.InfoBubble
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.permissions_asked_in_context
import app.tandemforactual.ui.generated.resources.permissions_none
import org.jetbrains.compose.resources.stringResource

/** The same permissions the first run asks for, so one turned down then can be allowed later. */
@Composable
internal fun PermissionsScreen(permissions: List<DevicePermission>) {
    PageColumn {
        if (permissions.isEmpty()) {
            InfoBubble(stringResource(Res.string.permissions_none))
        } else {
            DevicePermissionsCard(permissions, offerNotNow = false)
        }
        InfoBubble(stringResource(Res.string.permissions_asked_in_context))
    }
}
