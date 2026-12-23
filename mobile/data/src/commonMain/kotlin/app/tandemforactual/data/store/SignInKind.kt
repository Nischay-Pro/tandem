package app.tandemforactual.data.store

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What a principal says about who signed in. */
enum class SignInKind {
    /** The one sign-in of a server without separate people, or a sign-in saved before Tandem recorded the person. */
    SHARED,

    /** An API key, whose person the server doesn't name. */
    API_KEY,

    /** One person in the server's user directory. */
    PERSON,
}

private const val PRINCIPAL_PREFIX = "actual:"
private const val PERSON_MARK = "#"
private const val API_KEY_MARK = "#key:"
internal const val SERVER_URL_FIELD = "serverUrl"
internal const val PRINCIPAL_FIELD = "principalId"

fun sharedPrincipal(host: String): String = "$PRINCIPAL_PREFIX$host"

/** The person [userId] of the server [shared] names. */
fun personPrincipal(
    shared: String,
    userId: String,
): String = "$shared$PERSON_MARK$userId"

/** An API key of the server [shared] names, told apart by [keyHash] so the key itself is never kept. */
fun apiKeyPrincipal(
    shared: String,
    keyHash: String,
): String = "$shared$API_KEY_MARK$keyHash"

fun signInKind(principalId: String): SignInKind =
    when {
        API_KEY_MARK in principalId -> SignInKind.API_KEY
        principalId.startsWith(PRINCIPAL_PREFIX) && PERSON_MARK !in principalId -> SignInKind.SHARED
        else -> SignInKind.PERSON
    }

/** The server's id for the person [principalId] names, or null when it names none. */
fun personId(principalId: String): String? = principalId.substringAfter(PERSON_MARK).takeIf { signInKind(principalId) == SignInKind.PERSON }

/** The [SignInKind] of an owner named as [serverIdentity] names it. */
fun ownerKind(owner: String): SignInKind = signInKind(identityField(owner, PRINCIPAL_FIELD).orEmpty())

/** The server's id for the person [owner] names; null for a shared sign-in or an API key, blank once they signed out. */
fun ownerPerson(owner: String): String? = personId(identityField(owner, PRINCIPAL_FIELD).orEmpty())

/** The address of the server [owner] signed in to, or null when it names none. */
fun ownerServerUrl(owner: String): String? = identityField(owner, SERVER_URL_FIELD)

/** Who this device belongs to after [owner] signs out of a server with separate people: nobody, so no budget shows. */
fun signedOutOwner(owner: String): String =
    serverIdentity(
        identityField(owner, SERVER_URL_FIELD).orEmpty(),
        personPrincipal(identityField(owner, PRINCIPAL_FIELD).orEmpty().substringBefore(PERSON_MARK), ""),
    )

/** Whether two owners, named as [serverIdentity] names them, signed in to the same server. */
fun sameActualServer(
    first: String,
    second: String,
): Boolean = first == second || identityField(first, SERVER_URL_FIELD).let { it != null && it == identityField(second, SERVER_URL_FIELD) }

private fun identityField(
    owner: String,
    name: String,
): String? {
    val identity =
        try {
            Json.parseToJsonElement(owner) as? JsonObject
        } catch (_: SerializationException) {
            null
        }
    return (identity?.get(name) as? JsonPrimitive)?.contentOrNull
}
