@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.export

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.ui.core.session.HELD_BACKUP_LOCKED_LIMIT_MILLIS
import app.tandemforactual.ui.core.session.HeldBackup
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import kotlinx.coroutines.delay

/**
 * Keeps a picked backup only while it can still be restored from: it goes when the user leaves the backup screen, signs
 * out, switches budget or erases, and after [HELD_BACKUP_LOCKED_LIMIT_MILLIS] locked. The app lock alone keeps it.
 */
@Composable
internal fun HeldBackupLifetime(
    route: AppRoute,
    locked: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    held: HeldBackup = mobileSession.pickedBackup,
) {
    LaunchedEffect(locked) {
        held.lockChanged(locked)
        if (locked) {
            delay(HELD_BACKUP_LOCKED_LIMIT_MILLIS)
            held.expireIfStale()
        }
    }
    LaunchedEffect(route, locked) { if (!locked && route != AppRoute.EXPORT) held.forget() }
    LaunchedEffect(state.selectedBudgetId, state.serverUrl) { held.forget() }
}
