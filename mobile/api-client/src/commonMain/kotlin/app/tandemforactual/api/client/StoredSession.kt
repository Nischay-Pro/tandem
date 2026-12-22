package app.tandemforactual.api.client

import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.SignInKind
import app.tandemforactual.data.store.serverIdentity
import app.tandemforactual.data.store.signInKind
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

internal const val PERSON_CONFIRMED_FIELD = "personConfirmed"

/** The server and account a stored session signs in to, named as [serverIdentity] names them; null when unreadable. */
fun storedSessionServer(value: String): String? {
    val root = storedSessionFields(value)
    val serverUrl = root?.serverText("serverUrl")
    val principalId = root?.serverText("principalId")
    return if (serverUrl == null || principalId == null) null else serverIdentity(serverUrl, principalId)
}

private fun storedSessionFields(value: String): JsonObject? =
    try {
        Json.parseToJsonElement(value) as? JsonObject
    } catch (_: SerializationException) {
        null
    }

/** False only for a session saved before Tandem asked the server who it belongs to. */
internal fun JsonObject.personConfirmed(): Boolean =
    signInKind(serverText("principalId").orEmpty()) != SignInKind.SHARED || serverText(PERSON_CONFIRMED_FIELD) == "true"

/**
 * False while a server switch has saved the new sign-in but not yet moved the budgets to it, and until the app has asked
 * the server who an older sign-in belongs to, so background work waits.
 */
fun storedSessionIsActive(
    value: String,
    preferences: Map<String, String>,
): Boolean {
    val active = preferences[AppPreferencesStore.ACTIVE_SERVER_KEY].orEmpty()
    val confirmed = storedSessionFields(value)?.personConfirmed() != false
    return confirmed && (active.isBlank() || storedSessionServer(value) == active)
}
