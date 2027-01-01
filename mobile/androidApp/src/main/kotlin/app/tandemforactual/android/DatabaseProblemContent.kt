package app.tandemforactual.android

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import app.tandemforactual.data.database.DatabaseProblem
import app.tandemforactual.data.database.keepDatabaseAside
import app.tandemforactual.ui.app.DatabaseProblemScreen

internal fun ComponentActivity.showDatabaseProblem(
    problem: DatabaseProblem,
    path: String,
) = setContent {
    DatabaseProblemScreen(
        problem,
        onStartFresh = {
            keepDatabaseAside(path)
            recreate()
        },
    )
}
