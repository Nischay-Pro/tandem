package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import app.tandemforactual.data.planning.PlanningFolder
import app.tandemforactual.ui.core.platform.rememberBackupFolderPicker

/** Which folder this platform offers for planning sync, so the choice can be named the way people know it. */
enum class PlanningFolderKind {
    /** A folder in iCloud Drive or Files. */
    ICLOUD,

    /** A folder on the device, which a cloud app may keep in step with other devices. */
    DEVICE,
}

/** How this platform picks a folder for planning sync and opens it again from its stored location. */
class PlanningFolders(
    val kind: PlanningFolderKind,
    val open: (location: String) -> PlanningFolder,
    val picker: @Composable (onPicked: (location: String, label: String) -> Unit) -> (() -> Unit)? = { rememberBackupFolderPicker(it) },
)

/** The platform's [PlanningFolders]; without them the folder choice isn't offered. */
val LocalPlanningFolders = staticCompositionLocalOf<PlanningFolders?> { null }
