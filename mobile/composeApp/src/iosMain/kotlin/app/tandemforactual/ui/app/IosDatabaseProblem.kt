package app.tandemforactual.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import app.tandemforactual.data.database.databaseProblem
import app.tandemforactual.data.database.keepDatabaseAside
import app.tandemforactual.data.database.tandemDatabasePath
import app.tandemforactual.ui.core.platform.finishInterruptedIosErase
import platform.UIKit.UIViewController

/** Shown instead of the app when this version can't open the data on the device, or null when it can. */
internal fun iosDatabaseProblemViewController(): UIViewController? {
    finishInterruptedIosErase()
    val path = tandemDatabasePath()
    val problem = databaseProblem(path) ?: return null
    return ComposeUIViewController {
        var startedFresh by remember { mutableStateOf(false) }
        DatabaseProblemScreen(
            problem,
            onStartFresh = {
                keepDatabaseAside(path)
                startedFresh = true
            },
            reopen = startedFresh,
        )
    }
}
