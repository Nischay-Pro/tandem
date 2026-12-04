package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.lazy.LazyListScope
import app.tandemforactual.ui.core.session.ServerUpdateNotice
import app.tandemforactual.ui.core.ui.SyncNoticeCard
import app.tandemforactual.ui.design.templates.tandemListItemModifier
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_center_actual_ending_detail
import app.tandemforactual.ui.generated.resources.sync_center_actual_ending_title
import app.tandemforactual.ui.generated.resources.sync_center_actual_outdated_detail
import app.tandemforactual.ui.generated.resources.sync_center_actual_outdated_title
import app.tandemforactual.ui.generated.resources.sync_center_gateway_outdated_detail
import app.tandemforactual.ui.generated.resources.sync_center_gateway_outdated_title
import com.composables.icons.lucide.CircleArrowUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import org.jetbrains.compose.resources.stringResource

/** One row per server component that should be updated, naming it and the version it runs. */
internal fun LazyListScope.serverVersionNoticeItems(notices: List<ServerUpdateNotice>) {
    notices.forEach { notice ->
        when (notice) {
            is ServerUpdateNotice.Gateway -> {
                item(key = "sync-center-gateway-version") {
                    SyncNoticeCard(
                        Lucide.CircleArrowUp,
                        tandemPalette.accent,
                        stringResource(Res.string.sync_center_gateway_outdated_title, notice.version),
                        stringResource(Res.string.sync_center_gateway_outdated_detail),
                        onClick = null,
                        modifier = tandemListItemModifier(tandemReduceMotion),
                    )
                }
            }

            is ServerUpdateNotice.Actual -> {
                item(key = "sync-center-actual-version") {
                    SyncNoticeCard(
                        Lucide.TriangleAlert,
                        tandemPalette.warning,
                        stringResource(Res.string.sync_center_actual_outdated_title, notice.version),
                        stringResource(Res.string.sync_center_actual_outdated_detail, notice.minimum),
                        onClick = null,
                        modifier = tandemListItemModifier(tandemReduceMotion),
                    )
                }
            }

            is ServerUpdateNotice.ActualEndingSoon -> {
                item(key = "sync-center-actual-ending") {
                    SyncNoticeCard(
                        Lucide.CircleArrowUp,
                        tandemPalette.warning,
                        stringResource(Res.string.sync_center_actual_ending_title, notice.version),
                        stringResource(Res.string.sync_center_actual_ending_detail, notice.next),
                        onClick = null,
                        modifier = tandemListItemModifier(tandemReduceMotion),
                    )
                }
            }
        }
    }
}
