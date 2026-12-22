package app.tandemforactual.api.client

import app.tandemforactual.data.json.intOrNull
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

suspend fun ActualServerClient.status(): ActualServerStatus {
    val bootstrap = json(http.get("$base/account/needs-bootstrap")).getValue("data").jsonObject
    val methods =
        json(http.get("$base/account/login-methods")).getValue("methods").jsonArray.map {
            val method = it.jsonObject
            ActualLoginMethod(
                method.serverText("method") ?: "password",
                (method["active"] as? JsonPrimitive)?.let { active ->
                    active.intOrNull?.let { n -> n != 0 }
                        ?: (active.content == "true")
                }
                    ?: false,
                method.serverText("displayName"),
            )
        }
    val bootstrapped = (bootstrap["bootstrapped"] as? JsonPrimitive)?.content == "true"
    return ActualServerStatus(bootstrapped, methods)
}

suspend fun ActualServerClient.signIn(password: String): String {
    val response =
        http.post("$base/account/login") {
            contentType(ContentType.Application.Json)
            setBody(
                buildJsonObject {
                    put("loginMethod", "password")
                    put("password", password)
                }.toString(),
            )
        }
    val token =
        json(response)["data"]?.jsonObject?.serverText("token") ?: throw ActualServerException("invalid-password", response.status.value)
    this.token = token
    return token
}

/** Starts OpenID sign-in; Actual redirects to [returnUrl]`/openid-cb?token=…` once the provider signs the user in. */
suspend fun ActualServerClient.startOpenId(returnUrl: String): String {
    val response =
        http.post("$base/account/login") {
            contentType(ContentType.Application.Json)
            setBody(
                buildJsonObject {
                    put("loginMethod", OPEN_ID_METHOD)
                    put("returnUrl", returnUrl)
                }.toString(),
            )
        }
    return json(response)["data"]?.jsonObject?.serverText("returnUrl")
        ?: throw ActualServerException("openid-unavailable", response.status.value)
}

suspend fun ActualServerClient.validate(): Boolean = signedInAccount() != null

/** The account the server says is signed in, or null when it no longer accepts the sign-in. */
internal suspend fun ActualServerClient.signedInAccount(): JsonObject? {
    val response = http.get("$base/account/validate") { auth() }
    if (response.status == HttpStatusCode.Unauthorized || response.status == HttpStatusCode.Forbidden) return null
    return try {
        json(response)["data"] as? JsonObject ?: JsonObject(emptyMap())
    } catch (error: ActualServerException) {
        if (response.status.isSuccess() && error.reason in setOf("unauthorized", "token-expired")) null else throw error
    }
}

/** Whether the signed-in user is an admin, who alone may set server-wide bank credentials. */
suspend fun ActualServerClient.isAdmin(): Boolean =
    json(http.get("$base/account/validate") { auth() })["data"]?.jsonObject?.serverText("permission") == "ADMIN"
