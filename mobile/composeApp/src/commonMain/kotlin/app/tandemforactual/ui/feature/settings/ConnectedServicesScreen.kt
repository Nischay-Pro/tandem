@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.externalConnections
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.feature.about.ConnectedServiceRows
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.about_services
import app.tandemforactual.ui.generated.resources.about_services_detail
import app.tandemforactual.ui.generated.resources.connections_all_services
import app.tandemforactual.ui.generated.resources.connections_page_intro
import app.tandemforactual.ui.generated.resources.connections_what_is_shared
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Network
import org.jetbrains.compose.resources.stringResource

/** Each opt-in network feature as a switch, with what it sends and every service Tandem can contact one tap away. */
@Composable
internal fun ConnectedServicesScreen(state: AppState) {
    var sharedOpen by rememberSaveable { mutableStateOf(false) }
    var servicesOpen by rememberSaveable { mutableStateOf(false) }
    PageColumn {
        InlineMessage(stringResource(Res.string.connections_page_intro), InlineMessageKind.INFO)
        SurfaceCard {
            externalConnections.forEachIndexed { index, connection ->
                if (index > 0) DividerLine()
                ToggleRow(stringResource(connection.title), stringResource(connection.subtitle), connection.isOn(state)) {
                    connection.turn(state, it)
                }
                connection.advanced?.let { advanced -> AnimatedReveal(visible = connection.isOn(state)) { advanced(state) } }
            }
        }
        SurfaceCard {
            ListRow(
                stringResource(Res.string.connections_what_is_shared),
                leading = RowLeading.Icon(Lucide.Eye),
                onClick = { sharedOpen = true },
            )
            DividerLine()
            ListRow(
                stringResource(Res.string.connections_all_services),
                leading = RowLeading.Icon(Lucide.Network),
                onClick = { servicesOpen = true },
            )
        }
    }
    SettingsInfoSheet(sharedOpen, stringResource(Res.string.connections_what_is_shared), connectionsShared()) { sharedOpen = false }
    ConnectedServicesSheet(servicesOpen) { servicesOpen = false }
}

/** Every service Tandem can contact, the same list as in About, without leaving this page. */
@Composable
private fun ConnectedServicesSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    TandemTaskSheet(visible = visible, onDismissRequest = onDismiss, onDismissed = {}) {
        SheetCard(
            modifier = Modifier.padding(bottom = TandemSpacing.large),
            header = {
                TandemModalHeader(
                    stringResource(Res.string.about_services),
                    onClose = onDismiss,
                    titleSize = TandemTypography.cardTitle,
                )
            },
        ) {
            InlineMessage(stringResource(Res.string.about_services_detail), InlineMessageKind.INFO)
            ConnectedServiceRows()
        }
    }
}

internal fun connectionsShared(): List<InfoGroup> = externalConnections.map { InfoGroup(it.title, it.shared) }
