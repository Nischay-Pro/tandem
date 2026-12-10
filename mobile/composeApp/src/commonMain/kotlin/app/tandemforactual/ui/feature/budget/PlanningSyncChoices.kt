@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.ChoiceRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_sync_backend_detail
import app.tandemforactual.ui.generated.resources.planning_sync_backend_gateway
import app.tandemforactual.ui.generated.resources.planning_sync_backend_gateway_detail
import app.tandemforactual.ui.generated.resources.planning_sync_backend_off
import app.tandemforactual.ui.generated.resources.planning_sync_backend_off_detail
import app.tandemforactual.ui.generated.resources.planning_sync_backend_title
import app.tandemforactual.ui.generated.resources.planning_sync_backend_webdav
import app.tandemforactual.ui.generated.resources.planning_sync_backend_webdav_detail
import app.tandemforactual.ui.generated.resources.planning_sync_backend_webdav_missing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Where this device syncs planning details: off, Tandem's extension service, or a WebDAV folder. */
@Composable
internal fun PlanningSyncChoices(state: AppState) {
    val webDavDetail =
        if (state.automaticBackup.webDavUrl == null) {
            Res.string.planning_sync_backend_webdav_missing
        } else {
            Res.string.planning_sync_backend_webdav_detail
        }
    val choices =
        listOf(
            Triple(PlanningSyncBackend.OFF, Res.string.planning_sync_backend_off, Res.string.planning_sync_backend_off_detail),
            Triple(PlanningSyncBackend.GATEWAY, Res.string.planning_sync_backend_gateway, Res.string.planning_sync_backend_gateway_detail),
            Triple(PlanningSyncBackend.WEBDAV, Res.string.planning_sync_backend_webdav, webDavDetail),
        )
    SectionCard(stringResource(Res.string.planning_sync_backend_title), stringResource(Res.string.planning_sync_backend_detail)) {
        choices.forEachIndexed { index, (backend, title, detail) ->
            if (index > 0) DividerLine()
            PlanningSyncChoice(backend, title, detail, state)
        }
    }
}

@Composable
private fun PlanningSyncChoice(
    backend: PlanningSyncBackend,
    title: StringResource,
    detail: StringResource,
    state: AppState,
) {
    ChoiceRow(
        stringResource(title),
        stringResource(detail),
        selected = state.planningSyncBackend == backend,
    ) { state.planningSyncBackend = backend }
}
