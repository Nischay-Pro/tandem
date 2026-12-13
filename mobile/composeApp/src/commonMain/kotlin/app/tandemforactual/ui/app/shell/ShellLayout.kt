package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.WorkspaceLayout

/** Which tab shell, header, rail and workspace panes the scaffold shows in this composition. */
internal class ShellLayout(
    val tabShellRoute: AppRoute?,
    val shellHeaderRoute: AppRoute,
    val workspaceLayout: WorkspaceLayout,
    val workspaceActive: Boolean,
    val workspacePanes: List<AppRoute>,
    val showRail: Boolean,
    val imeVisible: Boolean,
) {
    val stationaryTabShell = tabShellRoute != null
}
