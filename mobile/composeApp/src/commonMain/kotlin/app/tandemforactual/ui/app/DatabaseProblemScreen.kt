@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.data.database.DatabaseProblem
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.ErrorState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.database_problem_new
import app.tandemforactual.ui.generated.resources.database_problem_new_title
import app.tandemforactual.ui.generated.resources.database_problem_old
import app.tandemforactual.ui.generated.resources.database_problem_old_title
import app.tandemforactual.ui.generated.resources.database_problem_reopen
import app.tandemforactual.ui.generated.resources.database_problem_start_fresh
import org.jetbrains.compose.resources.stringResource

/**
 * Shown instead of the app when this version can't open the data on the device. [onStartFresh] keeps an old database
 * aside; a newer one has no button, as only updating opens it. [reopen] asks for a restart where the app can't do it.
 */
@Composable
fun DatabaseProblemScreen(
    problem: DatabaseProblem,
    onStartFresh: () -> Unit,
    reopen: Boolean = false,
) {
    val tooOld = problem == DatabaseProblem.TOO_OLD
    TandemTheme(mode = ThemeMode.SYSTEM, accent = AccentChoice.ACTUAL_PURPLE) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(tandemPalette.background)
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(TandemSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.screen, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ErrorState(
                message =
                    stringResource(
                        when {
                            reopen -> Res.string.database_problem_reopen
                            tooOld -> Res.string.database_problem_old
                            else -> Res.string.database_problem_new
                        },
                    ),
                onRetry = null,
                title =
                    stringResource(if (tooOld) Res.string.database_problem_old_title else Res.string.database_problem_new_title),
            )
            if (tooOld && !reopen) {
                TandemActionButton(
                    stringResource(Res.string.database_problem_start_fresh),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.fillMaxWidth(),
                    onClick = onStartFresh,
                )
            }
        }
    }
}
