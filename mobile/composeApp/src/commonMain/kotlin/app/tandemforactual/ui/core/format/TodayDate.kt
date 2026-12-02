@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay

private val LocalTodayIsoDate = compositionLocalOf { platformTodayIsoDate() }

/** Today's local ISO date, so “Today” and “Yesterday” never go stale. */
@Composable
internal fun rememberTodayIsoDate(): String = LocalTodayIsoDate.current

/** Provides today's date to the app: re-read when the app comes forward and at each local midnight, never polled. */
@Composable
internal fun ProvideTodayIsoDate(
    appInForeground: Boolean,
    content: @Composable () -> Unit,
) {
    val today by produceState(platformTodayIsoDate(), appInForeground) {
        if (!appInForeground) return@produceState
        while (true) {
            value = platformTodayIsoDate()
            delay(platformMillisUntilNextDay())
        }
    }
    CompositionLocalProvider(LocalTodayIsoDate provides today, content = content)
}
