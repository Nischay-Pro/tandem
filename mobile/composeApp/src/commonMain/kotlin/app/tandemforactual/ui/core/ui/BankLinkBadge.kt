@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.ui.core.MILLIS_PER_DAY
import app.tandemforactual.ui.design.rows.RowBadge
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_badge_linked
import app.tandemforactual.ui.generated.resources.bank_badge_sync_behind
import app.tandemforactual.ui.generated.resources.bank_badge_sync_failed
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

private const val STALE_AFTER_MILLIS = 3 * MILLIS_PER_DAY

/** No mark when unlinked; green when synced lately, amber when it hasn’t synced in days, red when its last sync failed. */
@Composable
internal fun bankLinkBadge(
    link: LinkedAccount?,
    nowMillis: Long,
): RowBadge? {
    link ?: return null
    val palette = tandemPalette
    val last = link.lastSyncMillis
    return when {
        link.failure != null -> {
            RowBadge(null, palette.negative, stringResource(Res.string.bank_badge_sync_failed))
        }

        last == null || nowMillis - last > STALE_AFTER_MILLIS -> {
            RowBadge(Lucide.Clock, palette.warning, stringResource(Res.string.bank_badge_sync_behind))
        }

        else -> {
            RowBadge(Lucide.Link, palette.positive, stringResource(Res.string.bank_badge_linked))
        }
    }
}
