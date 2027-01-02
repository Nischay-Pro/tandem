package app.tandemforactual.ui.core.session

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.ReceiptPhotos
import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalAlert
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.isLocked
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.session.planning.ReceiptPhotoRemoval
import app.tandemforactual.ui.core.session.planning.removePast
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_receipts_removed
import app.tandemforactual.ui.generated.resources.session_receipts_removed_title
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.getString

/** What to say when photos were removed to keep within the budget's receipt photo settings, or null when none were. */
internal fun receiptPhotoRemovalMessage(removal: ReceiptPhotoRemoval): UiText? =
    removal.total.takeIf { it > 0 }?.let { pluralUiText(Res.plurals.session_receipts_removed, it, it) }

/**
 * Keeps receipt photos within their settings during background sync on either platform, and says what it removed. Nothing
 * is removed while the budget is read-only.
 */
object ReceiptPhotoReminders {
    /** Removes photos too old or over the limit, and returns the notification to post, or null when none were removed. */
    suspend fun alert(
        database: TandemDatabase,
        planningDatabase: TandemDatabase,
        planningKeys: DeviceCredentialStore?,
        budgetId: String,
        now: Long,
    ): LocalAlert? {
        val lock = PreferenceWriteLock(database)
        if (lock.isLocked()) return null
        val key = PlanningKeyring(planningKeys).existingKey(budgetId) ?: return null
        val store = PlanningStore(planningDatabase.planningRecordDao(), budgetId, PlanningCipher(key), writeLock = lock) { now }
        val photos = ReceiptPhotos(store, { now })
        val allowed = AppPreferencesStore(database).receiptPhotoRemovalAllowed(budgetId)
        val removal = photos.removePast(photos.settings().first(), now, allowed)
        val message = receiptPhotoRemovalMessage(removal)?.load(maskNames = false) ?: return null
        return LocalAlert(AlertKind.RECEIPT_PHOTOS, getString(Res.string.session_receipts_removed_title), message)
    }
}
