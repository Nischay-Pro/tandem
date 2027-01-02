package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.data.planning.ReceiptPhotoUsage
import app.tandemforactual.ui.core.BYTES_PER_MEGABYTE
import app.tandemforactual.ui.core.format.fileSize
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.receiptPhotoSettings
import app.tandemforactual.ui.core.session.planning.receiptPhotoUsage
import app.tandemforactual.ui.core.session.planning.receiptPhotosWaiting
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.templates.AttentionBanner
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_receipts_almost_full_detail
import app.tandemforactual.ui.generated.resources.sync_receipts_almost_full_title
import app.tandemforactual.ui.generated.resources.sync_receipts_due_detail
import app.tandemforactual.ui.generated.resources.sync_receipts_due_title
import app.tandemforactual.ui.generated.resources.sync_receipts_manage
import app.tandemforactual.ui.generated.resources.sync_receipts_review
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The share of the storage limit at which the almost-full notice shows. */
private const val ALMOST_FULL = 0.9

/** The storage limit in bytes when receipt photos fill at least nine tenths of it, or null otherwise. */
internal fun receiptPhotosAlmostFull(
    settings: ReceiptPhotoSettings,
    usage: ReceiptPhotoUsage,
): Long? {
    val limit = settings.limitMegabytes * BYTES_PER_MEGABYTE
    return limit.takeIf { it > 0 && usage.bytes >= it * ALMOST_FULL }
}

/** Says when receipt photos wait to be kept or removed, or else are close to their storage limit. */
@Composable
internal fun ReceiptPhotoStorageBanner(
    budgetId: String,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val settings by remember(budgetId, mobileSession.databaseGeneration) {
        mobileSession.receiptPhotoSettings(budgetId)
    }.collectAsState(ReceiptPhotoSettings())
    val usage by remember(budgetId, mobileSession.databaseGeneration) {
        mobileSession.receiptPhotoUsage(budgetId)
    }.collectAsState(ReceiptPhotoUsage(0, 0))
    val due by remember(budgetId, mobileSession.databaseGeneration) {
        mobileSession.receiptPhotosWaiting(budgetId)
    }.collectAsState(null)
    val waiting = due?.keys?.size ?: 0
    AnimatedReveal(visible = waiting > 0) {
        AttentionBanner(
            stringResource(Res.string.sync_receipts_due_title),
            pluralStringResource(Res.plurals.sync_receipts_due_detail, waiting, formatInteger(waiting)),
            stringResource(Res.string.sync_receipts_review),
        ) { navigation.open(AppRoute.RECEIPT_PHOTOS) }
    }
    val limit = receiptPhotosAlmostFull(settings, usage).takeIf { waiting == 0 }
    AnimatedReveal(visible = limit != null) {
        AttentionBanner(
            stringResource(Res.string.sync_receipts_almost_full_title),
            stringResource(
                Res.string.sync_receipts_almost_full_detail,
                fileSize(usage.bytes).resolve(),
                fileSize(limit ?: 0).resolve(),
            ),
            stringResource(Res.string.sync_receipts_manage),
        ) { navigation.open(AppRoute.RECEIPT_PHOTOS) }
    }
}
