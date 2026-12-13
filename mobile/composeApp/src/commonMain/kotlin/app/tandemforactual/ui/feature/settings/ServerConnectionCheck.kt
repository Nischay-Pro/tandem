@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.MILLIS_PER_MINUTE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.platformFormatTimeAtEpochMilliseconds
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.loadBudgets
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.server_check_connection
import app.tandemforactual.ui.generated.resources.server_checked_at
import app.tandemforactual.ui.generated.resources.server_checked_just_now
import app.tandemforactual.ui.generated.resources.server_checking
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val JUST_NOW_MILLIS = MILLIS_PER_MINUTE

/** When the connection was last checked from here: just now for a minute, then the time. */
internal fun connectionCheckedLabel(
    checking: Boolean,
    checkedAtMillis: Long?,
    nowMillis: Long,
    formatTime: (Long) -> String = ::platformFormatTimeAtEpochMilliseconds,
): UiText? =
    when {
        checking -> uiText(Res.string.server_checking)
        checkedAtMillis == null -> null
        nowMillis - checkedAtMillis < JUST_NOW_MILLIS -> uiText(Res.string.server_checked_just_now)
        else -> uiText(Res.string.server_checked_at, formatTime(checkedAtMillis))
    }

/** Asks the server again; the server row above shows whether it answered. */
@Composable
internal fun CheckConnectionRow(mobileSession: TandemMobileSession) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var checkedAt by rememberSaveable { mutableStateOf<Long?>(null) }
    var now by remember { mutableLongStateOf(mobileSession.nowEpochMillis()) }
    LaunchedEffect(checkedAt) {
        now = mobileSession.nowEpochMillis()
        val since = checkedAt ?: return@LaunchedEffect
        delay((JUST_NOW_MILLIS - (now - since)).coerceAtLeast(0L))
        now = mobileSession.nowEpochMillis()
    }
    ListRow(
        stringResource(Res.string.server_check_connection),
        connectionCheckedLabel(checking, checkedAt, now)?.resolve(),
        leading = RowLeading.Icon(Lucide.RefreshCw),
        options = ListRowOptions(showChevron = false),
        onClick = {
            if (!checking) {
                checking = true
                scope.launch {
                    try {
                        mobileSession.loadBudgets()
                    } finally {
                        checking = false
                        checkedAt = mobileSession.nowEpochMillis()
                    }
                }
            }
        },
    )
}
