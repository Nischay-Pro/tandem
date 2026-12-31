package app.tandemforactual.ui.core.session

import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.actual.ActualBudgetKey
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ActualKeyCheck
import app.tandemforactual.data.actual.ActualTimestamp
import app.tandemforactual.data.actual.MerkleTrie
import app.tandemforactual.data.actual.MessageEnvelope
import app.tandemforactual.data.actual.SyncProtocol
import app.tandemforactual.data.actual.SyncResponse
import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.SealedKey
import app.tandemforactual.ui.core.EMPTY_BUDGET
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import java.io.File
import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.CompletableDeferred

/** An Actual server with one empty budget, [encrypted] with [SEALED_COPY_PASSWORD] unless told not to, that downloads and syncs. */
internal class EncryptedActualServer(
    private val encrypted: Boolean = true,
) {
    var syncFails = false

    /** The file's current sync group, which a sync reset replaces. */
    var group = "budget-1"

    /** The sync groups the budget list names. */
    var listed = listOf("budget-1")

    private val key =
        ActualBudgetKey.derive("key-1", SEALED_COPY_PASSWORD, "c2FsdC1mb3ItdGFuZGVt", ActualKeyCheck.LEGACY_ITERATIONS)
    private val zip = ZipArchive.write(mapOf("db.sqlite" to File("src/commonMain/composeResources/$EMPTY_BUDGET").readBytes()))
    private val budget = key.encrypt(zip)
    private val messages = linkedMapOf<String, MessageEnvelope>()
    private var merkle = MerkleTrie.fromJson("{}")

    @Volatile var down = false

    /** While set, requests wait for it, as on a network that never answers. */
    @Volatile var held: CompletableDeferred<Unit>? = null

    /** While set, syncing is refused with this reason. */
    @Volatile var refusal: String? = null

    val http =
        HttpClient(
            MockEngine { request ->
                if (down) throw IOException("offline")
                held?.await()
                val refused = refusal?.takeIf { request.url.encodedPath == "/sync/sync" }
                if (refused != null) return@MockEngine respond(refused, HttpStatusCode.BadRequest)
                val meta = """{"keyId":"key-1","iv":"${b64(budget.iv)}","authTag":"${b64(budget.authTag)}"}"""
                val file = """"fileId":"file-1","groupId":"$group","name":"Home""""
                val entries =
                    listed.joinToString {
                        val entry = """"fileId":"file-1","groupId":"$it","name":"Home""""
                        if (encrypted) """{$entry,"encryptKeyId":"key-1"}""" else "{$entry}"
                    }
                val info = if (encrypted) """$file,"encryptMeta":$meta""" else file
                when (request.url.encodedPath) {
                    "/sync/sync" -> synced((request.body as OutgoingContent.ByteArrayContent).bytes())
                    "/sync/download-user-file" -> respond(if (encrypted) budget.data else zip)
                    "/sync/list-user-files" -> respond(ok("[$entries]"))
                    "/sync/get-user-file-info" -> respond(ok("{$info}"))
                    "/sync/user-get-key" -> respond(ok(SealedCopy.sealedKeyInfo("budget-1")))
                    "/account/login" -> respond(ok("""{"token":"tablet-token"}"""))
                    "/account/validate" -> respond(ok("""{"validated":true}"""))
                    else -> respond(ok("{}"))
                }
            },
        )

    /** What devices changed, in the order it arrived, as `dataset.column`. */
    @Synchronized
    fun received(): List<String> =
        messages.values.map { envelope ->
            val data =
                if (envelope.isEncrypted) key.decrypt(SyncProtocol.decodeEncryptedData(envelope.content)) else envelope.content
            SyncProtocol.decodeMessage(data).let { "${it.dataset}.${it.column}" }
        }

    private fun MockRequestHandleScope.synced(body: ByteArray) =
        if (syncFails) respond("", HttpStatusCode.InternalServerError) else respond(sync(body))

    private fun ok(data: String) = """{"status":"ok","methods":[{"method":"password"}],"data":$data}"""

    private fun b64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)

    @Synchronized
    private fun sync(body: ByteArray): ByteArray {
        val sent = SyncProtocol.decodeRequest(body)
        for (message in sent.messages) {
            if (messages.putIfAbsent(message.timestamp, message) == null) {
                merkle = merkle.insert(checkNotNull(ActualTimestamp.parse(message.timestamp)))
            }
        }
        val known = sent.messages.map { it.timestamp }.toSet()
        val missing = messages.values.filter { it.timestamp > sent.since && it.timestamp !in known }
        return SyncProtocol.encode(SyncResponse(missing, merkle.prune().toJson().toString()))
    }
}

/** Keeps downloaded copies as plain files, but treats them as sealed. */
internal class SealedFilesOnDisk : ActualBudgetFiles by SealedCopy {
    private val keyInfo = mutableMapOf<String, String>()
    private val files = mutableMapOf<String, File>()

    /** While set, the copy can't be opened, until a download replaces it. */
    @Volatile var unreadable = false

    override fun sealedKeyInfo(budgetId: String): String? = keyInfo[budgetId]

    override fun openSealed(
        budgetId: String,
        key: ByteArray,
    ): ActualDatabase? = files[budgetId]?.takeUnless { unreadable }?.let { ActualDatabase(AndroidSQLiteDriver().open(it.path)) }

    override fun installSealed(
        budgetId: String,
        bytes: ByteArray,
        key: ByteArray,
        keyInfo: String,
    ): ActualDatabase {
        unreadable = false
        files[budgetId] = File.createTempFile("sealed", ".sqlite").apply { writeBytes(bytes) }
        this.keyInfo[budgetId] = keyInfo
        return checkNotNull(openSealed(budgetId, key))
    }

    override fun installFile(
        budgetId: String,
        path: String,
        sealed: SealedKey?,
    ): ActualDatabase {
        val bytes = File(path).readBytes()
        File(path).delete()
        return installSealed(budgetId, bytes, checkNotNull(sealed).key, sealed.keyInfo)
    }
}
