package app.tandemforactual.ui.core.session

import android.database.SQLException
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
import app.tandemforactual.data.database.SpoiledCopies
import app.tandemforactual.ui.core.EMPTY_BUDGET
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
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

    /** A sync that brings changes is refused, while one that only asks for them goes through. */
    @Volatile var uploadsFail = false

    /** How often a sync brought changes, refused or not. */
    @Volatile var uploads = 0

    /** While set, the server takes what a sync sends, but the answer never arrives. */
    @Volatile var answersLost = false

    /** While set, what a sync sends is kept back and no answer arrives, until [deliverLate]. */
    @Volatile var holdsUploads = false

    private val late = mutableListOf<ByteArray>()

    /** The server takes what it was sent earlier, long after the device gave up on it. */
    fun deliverLate() {
        check(late.isNotEmpty())
        late.forEach(::sync)
        late.clear()
    }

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

    /** The status [refusal] comes with. */
    @Volatile var refusalStatus = HttpStatusCode.BadRequest

    /** While set, the server's record of what it has never matches a device's, as when a budget is out of sync. */
    @Volatile var disagrees = false

    /** While set, every request gets a proxy's answer for a server behind it that is down. */
    @Volatile var gateway = false

    /** The status [gateway] answers with. */
    @Volatile var gatewayStatus = HttpStatusCode.BadGateway

    /** Every request made, answered or not. */
    @Volatile var requests = 0

    val http =
        HttpClient(
            MockEngine { request ->
                requests += 1
                if (down) throw IOException("offline")
                held?.await()
                if (gateway) return@MockEngine respond("", gatewayStatus)
                val refused = refusal?.takeIf { request.url.encodedPath == "/sync/sync" }
                if (refused != null) return@MockEngine respond(refused, refusalStatus)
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

    private fun MockRequestHandleScope.synced(body: ByteArray): HttpResponseData {
        val uploading = SyncProtocol.decodeRequest(body).messages.isNotEmpty()
        if (uploading) uploads += 1
        if (holdsUploads && uploading) {
            late += body
            throw IOException("no answer")
        }
        val answer = if (syncFails || (uploadsFail && uploading)) null else sync(body)
        return if (answer == null || (answersLost && uploading)) respond("", HttpStatusCode.InternalServerError) else respond(answer)
    }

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
        val shown = if (disagrees) merkle.insert(checkNotNull(ActualTimestamp.parse(NEVER_SENT))) else merkle
        return SyncProtocol.encode(SyncResponse(missing, shown.prune().toJson().toString()))
    }
}

private const val NEVER_SENT = "2027-06-01T00:00:00.000Z-0000-0000000000000001"

/** Keeps downloaded copies as plain files, but treats those with a key as sealed. */
internal class SealedFilesOnDisk : ActualBudgetFiles by SealedCopy {
    private val keyInfo = mutableMapOf<String, String>()
    private val files = mutableMapOf<String, File>()

    /** While set, the copy can't be opened, until a download replaces it. */
    @Volatile var unreadable = false

    /** While set, SQLite calls the copy damaged, until a download replaces it. */
    @Volatile var damaged = false

    @Volatile var setAsideAsDamaged = 0

    override val spoiled =
        object : SpoiledCopies {
            override fun discard(budgetId: String) = error("No copy here is half made")

            override fun setAside(
                budgetId: String,
                label: String,
            ) {
                retire(budgetId, label)
                setAsideAsDamaged += 1
            }

            override val notices: Set<String> get() = emptySet()

            override fun forgetNotice(budgetId: String) = Unit
        }

    override fun sealedKeyInfo(budgetId: String): String? = keyInfo[budgetId]

    override fun open(budgetId: String): ActualDatabase? = files[budgetId]?.takeIf { budgetId !in keyInfo }?.let(::readable)

    /** A copy set aside is no longer the budget's, so the next open downloads it again. */
    override fun retire(
        budgetId: String,
        label: String,
    ) {
        files -= budgetId
        keyInfo -= budgetId
    }

    override fun openSealed(
        budgetId: String,
        key: ByteArray,
    ): ActualDatabase? = files[budgetId]?.takeUnless { unreadable }?.let(::readable)

    override fun installSealed(
        budgetId: String,
        bytes: ByteArray,
        key: ByteArray,
        keyInfo: String,
    ): ActualDatabase {
        unreadable = false
        damaged = false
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
        if (sealed != null) return installSealed(budgetId, bytes, sealed.key, sealed.keyInfo)
        damaged = false
        keyInfo -= budgetId
        files[budgetId] = File.createTempFile("plain", ".sqlite").apply { writeBytes(bytes) }
        return checkNotNull(open(budgetId))
    }

    private fun readable(file: File): ActualDatabase {
        if (damaged) throw SQLException("file is not a database")
        return ActualDatabase(AndroidSQLiteDriver().open(file.path))
    }
}
