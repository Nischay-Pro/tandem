package app.tandemforactual.ui.core.session

import app.tandemforactual.data.json.long
import app.tandemforactual.data.store.AppPreferencesStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Set once the person let this device remove receipt photos past [budgetId]'s age or storage limit. Both keys here stay
 * on this device: another device's answer or clock must not delete photos.
 */
internal fun receiptPhotoRemovalKey(budgetId: String) = "internal:receipt-photo-removal:$budgetId"

private fun orphansKey(budgetId: String) = "internal:receipt-photo-orphans:$budgetId"

internal suspend fun AppPreferencesStore.receiptPhotoRemovalAllowed(budgetId: String): Boolean = receiptPhotoRemovalKey(budgetId) in read()

/** When this device first saw each photo's transaction deleted. */
internal suspend fun AppPreferencesStore.receiptPhotoOrphans(budgetId: String): Map<String, Long> =
    read()[orphansKey(budgetId)]
        ?.let { saved -> runCatching { Json.parseToJsonElement(saved).jsonObject.mapValues { it.value.jsonPrimitive.long } }.getOrNull() }
        .orEmpty()

internal suspend fun AppPreferencesStore.saveReceiptPhotoOrphans(
    budgetId: String,
    firstSeen: Map<String, Long>,
) = putValue(orphansKey(budgetId), JsonObject(firstSeen.mapValues { JsonPrimitive(it.value) }).toString())
