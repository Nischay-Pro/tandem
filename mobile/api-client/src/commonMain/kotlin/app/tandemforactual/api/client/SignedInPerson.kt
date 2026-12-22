package app.tandemforactual.api.client

import app.tandemforactual.data.store.apiKeyPrincipal
import app.tandemforactual.data.store.personPrincipal
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** Asks who [signedIn], saved before Tandem recorded the person, belongs to. Nothing changes until [usePerson]. */
suspend fun TandemApiClient.readSignedInPerson(signedIn: AuthenticatedDevice): AuthenticatedDevice =
    sessionMutex.withLock {
        val client = requireServer()
        signedIn.copy(principalId = call { client.principal(signedIn.principalId) }, personConfirmed = true)
    }

/** Keeps [person] as who is signed in, so the saved sign-in names them. */
fun TandemApiClient.usePerson(person: AuthenticatedDevice) {
    device = person
}

/** Reads what [userId] can open; null is an API key, whose person the server doesn't name. */
suspend fun TandemApiClient.budgetAccess(userId: String?): BudgetAccess =
    sessionMutex.withLock {
        val client = requireServer()
        call {
            val people =
                client.listFiles().filter { !it.deleted }.mapNotNull { file ->
                    file.groupId?.let { budgetId -> budgetId to file.users.mapTo(mutableSetOf()) { it.userId } }
                }
            BudgetAccess(
                listed = people.mapTo(mutableSetOf()) { it.first },
                granted = people.filter { (_, users) -> users.any { it == userId } }.mapTo(mutableSetOf()) { it.first },
                shared = people.filter { it.second.size > 1 }.mapTo(mutableSetOf()) { it.first },
                onlyPerson = userId != null && client.peopleIds()?.all { it == userId } == true,
            )
        }
    }

/**
 * Who is signed in: [shared] itself on a server without separate people, otherwise the server's own id for the person.
 * [account] is what the server already said about the sign-in, if it was asked.
 */
internal suspend fun ActualServerClient.principal(
    shared: String,
    account: JsonObject? = null,
): String {
    val key = token?.takeIf { it.startsWith(API_KEY_PREFIX) }
    return when {
        account?.serverText("loginMethod") != OPEN_ID_METHOD && !offersOpenId() -> shared
        key != null -> apiKeyPrincipal(shared, sha256(key.encodeToByteArray()).toHexString())
        else -> personPrincipal(shared, userId(account ?: signedInAccount()))
    }
}

private fun userId(account: JsonObject?): String {
    if (account == null) throw ActualServerException("unauthorized", HttpStatusCode.Unauthorized.value)
    return account.serverText("userId") ?: throw ActualServerException("invalid-response")
}

/** Actual keeps separate people only while OpenID is set up, even for someone who signs in with the password. */
private suspend fun ActualServerClient.offersOpenId(): Boolean {
    val methods =
        json(http.get("$base/account/login-methods"))["methods"] as? JsonArray ?: throw ActualServerException("invalid-response")
    return methods.any { (it as? JsonObject)?.serverText("method") == OPEN_ID_METHOD }
}

/** The people in the server's user directory, or null when it can't be read. */
private suspend fun ActualServerClient.peopleIds(): List<String>? {
    val response = http.get("$base/admin/users/") { auth() }
    if (!response.status.isSuccess()) return null
    val people =
        try {
            Json.parseToJsonElement(response.bodyAsText()) as? JsonArray
        } catch (_: SerializationException) {
            null
        }
    return people?.mapNotNull { (it as? JsonObject)?.serverText("id") }
}

internal const val OPEN_ID_METHOD = "openid"
