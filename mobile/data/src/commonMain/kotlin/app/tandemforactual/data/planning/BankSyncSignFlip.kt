package app.tandemforactual.data.planning

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * An account whose bank sends amounts the other way round, so Tandem's bank sync reverses each one as it arrives. Actual
 * has no setting for this, so it lives with Tandem's planning records and syncs between Tandem devices.
 */
data class BankSyncSignFlip(
    val accountId: String,
) {
    val id: String get() = id(accountId)

    fun toJson(): JsonObject = jsonOf("accountId" to JsonPrimitive(accountId))

    companion object {
        const val TYPE = "planning.bank_sync_sign_flip"

        fun id(accountId: String) = "bankSyncFlip:$accountId"

        fun fromJson(body: JsonObject): BankSyncSignFlip? = body.text("accountId")?.takeIf { it.isNotBlank() }?.let(::BankSyncSignFlip)
    }
}
