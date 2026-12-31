@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode

/** The whole shell over [backStack], as the app draws it; [onShell] hands the test its shell state. */
@Composable
internal fun ShellUnderTest(
    state: AppState,
    session: TandemMobileSession,
    backStack: SnapshotStateList<AppRouteEntry>,
    onShell: (AppShellState) -> Unit = {},
) {
    val shell =
        remember { AppShellState(backStack, mutableStateOf(10L), mutableStateOf(""), mutableStateOf(false)).also(onShell) }
    TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
        val ctx =
            ShellContext(
                testShellEnvironment(),
                state,
                shell,
                BudgetScopedShellState(),
                session,
                ShellNavigator(shell, state, rememberCoroutineScope(), true),
                rememberSaveableStateHolder(),
                LocalUriHandler.current,
                TandemHaptics(LocalHapticFeedback.current, enabled = false),
            )
        ShellFrame(ctx, isAppInForeground = true)
    }
}
