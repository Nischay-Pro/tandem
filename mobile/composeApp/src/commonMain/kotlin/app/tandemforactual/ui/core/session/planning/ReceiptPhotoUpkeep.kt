package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.addedTransactionIds
import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.data.planning.ReceiptPhotoUsage
import app.tandemforactual.data.planning.ReceiptPhotos
import app.tandemforactual.data.planning.ReceiptPhotosDue
import app.tandemforactual.data.planning.adoptActualIds
import app.tandemforactual.data.planning.deleteAll
import app.tandemforactual.data.planning.due
import app.tandemforactual.data.planning.removeOrphans
import app.tandemforactual.data.store.countVisibleRecords
import app.tandemforactual.data.store.deletedTransactionKeys
import app.tandemforactual.data.store.knownTransactionKeys
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.ui.core.BYTES_PER_MEGABYTE
import app.tandemforactual.ui.core.MILLIS_PER_DAY
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.receiptPhotoOrphans
import app.tandemforactual.ui.core.session.receiptPhotoRemovalKey
import app.tandemforactual.ui.core.session.saveReceiptPhotoOrphans
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf

/** How long a photo waits for its transaction to reach Actual before it counts as left behind. */
internal const val RECEIPT_PHOTO_GRACE_MILLIS = 14 * MILLIS_PER_DAY

/** An average month, for keeping photos a number of months. */
private const val MONTH_MILLIS = 2_629_800_000L

/** The budget's receipt photo settings, off until turned on. */
internal fun SessionHost.receiptPhotoSettings(budgetId: String): Flow<ReceiptPhotoSettings> =
    receiptPhotos(budgetId)?.settings() ?: flowOf(ReceiptPhotoSettings())

/** How many photos the budget keeps and the space they take. */
internal fun SessionHost.receiptPhotoUsage(budgetId: String): Flow<ReceiptPhotoUsage> =
    receiptPhotos(budgetId)?.usage() ?: flowOf(ReceiptPhotoUsage(0, 0))

/** Saves the settings and, when they set a shorter time to keep photos, removes the photos past it straight away. */
internal suspend fun SessionHost.saveReceiptPhotoSettings(
    budgetId: String,
    settings: ReceiptPhotoSettings,
): Boolean {
    if (refuseWriteInReadOnlyMode()) return false
    return receiptPhotoAction(false) {
        val photos = receiptPhotos(budgetId) ?: return@receiptPhotoAction false
        photos.save(settings)
        removeExpired(budgetId, photos, settings)
        true
    }
}

/** Removes every receipt photo in the budget; the transactions stay as they are. Returns how many were removed. */
internal suspend fun SessionHost.deleteAllReceiptPhotos(budgetId: String): Int? {
    if (refuseWriteInReadOnlyMode()) return null
    return receiptPhotoAction(null) { receiptPhotos(budgetId)?.deleteAll() }
}

/** Photos removed automatically: past the time the settings keep them, and the oldest beyond the storage limit. */
internal data class ReceiptPhotoRemoval(
    val byAge: Int,
    val bySize: Int,
) {
    val total get() = byAge + bySize
}

/** The photos past the time or storage [settings] keep them for at [now], or null when there are none. */
internal suspend fun ReceiptPhotos.due(
    settings: ReceiptPhotoSettings,
    now: Long,
): ReceiptPhotosDue? =
    due(
        addedBefore = (now - settings.keepMonths * MONTH_MILLIS).takeIf { settings.keepMonths > 0 },
        limitBytes = (settings.limitMegabytes * BYTES_PER_MEGABYTE).takeIf { settings.limitMegabytes > 0 },
    )

/**
 * Removes photos past the time [settings] keep them, then the oldest beyond the storage limit. Nothing goes until the
 * person [allowed] it on this device, nor when so many would go at once that they are asked again.
 */
internal suspend fun ReceiptPhotos.removePast(
    settings: ReceiptPhotoSettings,
    now: Long,
    allowed: Boolean,
): ReceiptPhotoRemoval {
    val due = due(settings, now)?.takeIf { allowed && !it.unusuallyMany } ?: return ReceiptPhotoRemoval(0, 0)
    due.keys.forEach { delete(it) }
    return ReceiptPhotoRemoval(due.byAge.size, due.bySize.size)
}

/** The photos waiting for the person to keep or remove them, or null when none are. */
internal fun SessionHost.receiptPhotosWaiting(budgetId: String): Flow<ReceiptPhotosDue?> {
    val photos = receiptPhotos(budgetId) ?: return flowOf(null)
    val store = preferencesStore ?: return flowOf(null)
    val key = receiptPhotoRemovalKey(budgetId)
    return combine(photos.settings(), photos.attached(), store.observe(listOf(key))) { settings, _, saved ->
        photos.due(settings, nowEpochMillis())?.takeIf { key !in saved || it.unusuallyMany }
    }
}

/** Removes the [shown] photos that are still due, and from now on lets later ones go as the settings say. */
internal suspend fun SessionHost.removeWaitingReceiptPhotos(
    budgetId: String,
    shown: Set<String>,
): Boolean {
    if (refuseWriteInReadOnlyMode()) return false
    return receiptPhotoAction(false) {
        val photos = receiptPhotos(budgetId) ?: return@receiptPhotoAction false
        val store = preferencesStore ?: return@receiptPhotoAction false
        val due = photos.due(photos.settings().first(), nowEpochMillis())
        due?.keys?.filter { it in shown }?.forEach { photos.delete(it) }
        store.putValue(receiptPhotoRemovalKey(budgetId), "true")
        true
    }
}

/** Turns the age and storage limits off, so no photo is removed. */
internal suspend fun SessionHost.keepAllReceiptPhotos(budgetId: String): Boolean {
    if (refuseWriteInReadOnlyMode()) return false
    val settings = receiptPhotoSettings(budgetId).first()
    if (!saveReceiptPhotoSettings(budgetId, settings.copy(keepMonths = 0, limitMegabytes = 0))) return false
    preferencesStore?.remove(receiptPhotoRemovalKey(budgetId))
    return true
}

/**
 * Removes photos past the time or storage the budget keeps them for, and photos whose transaction was deleted here or on another
 * device. The second waits until the budget holds transactions, so a budget that hasn't downloaded never loses photos.
 * Photos an earlier version of Tandem kept under its own id move to their transaction's id. Nothing changes while the
 * budget is read-only. Returns what was removed for being too old or over the limit.
 */
internal suspend fun SessionHost.tidyReceiptPhotos(
    budgetId: String,
    readOnly: Boolean,
): ReceiptPhotoRemoval {
    val none = ReceiptPhotoRemoval(0, 0)
    val repository = repository ?: return none
    if (readOnly || writeLock.reasonFor(budgetId) != null) return none
    return receiptPhotoAction(none) {
        val photos = receiptPhotos(budgetId) ?: return@receiptPhotoAction none
        val expired = removeExpired(budgetId, photos, photos.settings().first())
        if (repository.countVisibleRecords(budgetId, TRANSACTION_RECORD) == 0L) return@receiptPhotoAction expired
        var earlierIds = emptySet<String>()
        photos.adoptActualIds { keys -> apiClient.addedTransactionIds(budgetId, keys).also { earlierIds = it.keys } }
        preferencesStore?.let { store ->
            val orphans =
                photos.removeOrphans(
                    RECEIPT_PHOTO_GRACE_MILLIS,
                    store.receiptPhotoOrphans(budgetId),
                    knownKeys = { repository.knownTransactionKeys(budgetId, it) + earlierIds },
                    deletedKeys = { repository.deletedTransactionKeys(budgetId, it) },
                )
            store.saveReceiptPhotoOrphans(budgetId, orphans.firstSeen)
        }
        expired
    }
}
