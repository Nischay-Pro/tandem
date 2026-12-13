package app.tandemforactual.api.client

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

suspend fun ActualServerClient.listFiles(): List<ActualRemoteFile> =
    json(http.get("$base/sync/list-user-files") { auth() }).getValue("data").jsonArray.map {
        val file = it.jsonObject
        ActualRemoteFile(
            fileId = file.serverText("fileId") ?: throw ActualServerException("invalid-response"),
            groupId = file.serverText("groupId"),
            name = file.serverText("name").orEmpty(),
            encryptKeyId = file.serverText("encryptKeyId"),
            deleted = (file["deleted"] as? JsonPrimitive)?.content.let { d -> d == "1" || d == "true" },
            users = (file["usersWithAccess"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.fileUser() },
        )
    }

private fun JsonObject.fileUser(): ActualFileUser? =
    serverText("userId")?.let { ActualFileUser(it, serverText("displayName"), serverText("userName"), serverText("owner") == "true") }

/** The live file holding the budget whose sync group is [groupId]. */
suspend fun ActualServerClient.budgetFile(groupId: String): ActualRemoteFile =
    listFiles().firstOrNull { !it.deleted && it.groupId == groupId } ?: throw ActualServerException("budget-unavailable")

suspend fun ActualServerClient.fileInfo(fileId: String): ActualFileInfo {
    val data =
        json(
            http.get("$base/sync/get-user-file-info") {
                auth()
                header("x-actual-file-id", fileId)
            },
        ).getValue("data").jsonObject
    return ActualFileInfo(
        fileId = data.serverText("fileId") ?: fileId,
        groupId = data.serverText("groupId"),
        name = data.serverText("name").orEmpty(),
        encryptMeta = data["encryptMeta"] as? JsonObject,
    )
}

suspend fun ActualServerClient.download(fileId: String): ByteArray {
    val response =
        http.get("$base/sync/download-user-file") {
            auth()
            header("x-actual-file-id", fileId)
        }
    if (!response.status.isSuccess()) throw failure(response)
    return response.bodyAsBytes()
}

/** Sends a budget zip as Actual's `upload` does, without a group id, so the server answers with a new sync group. */
suspend fun ActualServerClient.upload(
    fileId: String,
    name: String,
    body: ByteArray,
    encryptMeta: JsonObject?,
): String {
    val response =
        http.post("$base/sync/upload-user-file") {
            auth()
            header("x-actual-file-id", fileId)
            header("x-actual-name", name.encodeURLParameter())
            header("x-actual-format", "2")
            encryptMeta?.let { header("x-actual-encrypt-meta", it.toString()) }
            contentType(ContentType("application", "encrypted-file"))
            setBody(body)
        }
    return json(response).serverText("groupId") ?: throw ActualServerException("missing-group-id")
}

/** Clears the file's sync group, so devices still on it are told to download the budget again. */
suspend fun ActualServerClient.resetFile(fileId: String) {
    filePost("reset-user-file", buildJsonObject { put("fileId", fileId) })
}

/** Removes the file from the server, as Actual's Delete from server does; every device loses access to it. */
suspend fun ActualServerClient.deleteFile(fileId: String) {
    filePost("delete-user-file", buildJsonObject { put("fileId", fileId) })
}

suspend fun ActualServerClient.createKey(
    fileId: String,
    keyId: String,
    salt: String,
    test: String,
) {
    filePost(
        "user-create-key",
        buildJsonObject {
            put("fileId", fileId)
            put("keyId", keyId)
            put("keySalt", salt)
            put("testContent", test)
        },
    )
}

private suspend fun ActualServerClient.filePost(
    route: String,
    body: JsonObject,
) = json(
    http.post("$base/sync/$route") {
        auth()
        contentType(ContentType.Application.Json)
        setBody(body.toString())
    },
)

suspend fun ActualServerClient.keyInfo(fileId: String): ActualKeyInfo {
    val data = filePost("user-get-key", buildJsonObject { put("fileId", fileId) }).getValue("data").jsonObject
    return ActualKeyInfo(data.serverText("id"), data.serverText("salt"), data.serverText("test"))
}
