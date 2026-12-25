package app.tandemforactual.watch.link

import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddResult
import app.tandemforactual.watch.WatchQuickAddStatus
import app.tandemforactual.watch.WatchState
import app.tandemforactual.watch.WatchSummary
import java.math.BigInteger
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.experimental.xor
import kotlin.io.encoding.Base64
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Counts up from [seed], so every value is fixed and every call gets a different one. */
class FixedEntropy(
    private val seed: Int,
) : LinkEntropy {
    private var calls = 0

    override fun nextBytes(size: Int): ByteArray = ByteArray(size) { (seed * 31 + calls * 7 + it).toByte() }.also { calls++ }

    override fun newKeyPair(): LinkKeyPair =
        testKeyPair(
            byteArrayOf(1) + intBytes(seed) +
                ByteArray(27) {
                    (calls + it).toByte()
                },
        ).also { calls++ }
}

private val seeds = AtomicInteger(100)

/** A seed no other test uses, so no two tests derive the same session keys. */
fun nextSeed(): Int = seeds.incrementAndGet()

fun summaryNamed(name: String) =
    WatchSummary(version = WatchSummary.VERSION, state = WatchState.VISIBLE, budgetName = name, sentAtEpochMs = 1)

class FakeHandler : LinkServerHandler {
    var summary: WatchSummary? = summaryNamed("Home")
    var hangSummary = false
    var keepsShown = false
    var hangQuickAdd = false
    var quickAddFailure: Exception? = null
    val added = mutableListOf<String>()
    val unlinked = mutableListOf<String>()
    val connected = mutableListOf<String>()
    val paired = mutableListOf<String>()

    override fun paired(linkId: String) {
        paired += linkId
    }

    override suspend fun connected(linkId: String) {
        connected += linkId
    }

    override suspend fun summary(): SummaryAnswer {
        if (hangSummary) awaitCancellation()
        return if (keepsShown) SummaryAnswer.Keep else SummaryAnswer.Show(summary)
    }

    override suspend fun quickAdd(entry: WatchQuickAdd): WatchQuickAddResult {
        if (hangQuickAdd) awaitCancellation()
        quickAddFailure?.let { throw it }
        val status = if (entry.entryId in added) WatchQuickAddStatus.REPEATED else WatchQuickAddStatus.ADDED
        added += entry.entryId
        return WatchQuickAddResult(entry.entryId, status)
    }

    override suspend fun unlink(linkId: String) {
        unlinked += linkId
    }
}

class MemoryKeys : LinkKeyStore {
    val stored = mutableMapOf<String, ByteArray>()
    val unlinking = mutableSetOf<String>()
    var failure: Exception? = null
    var storing: CompletableDeferred<Unit>? = null
    val discarded = mutableListOf<String>()

    override suspend fun key(linkId: String): ByteArray? {
        failure?.let { throw it }
        return stored[linkId]
    }

    override suspend fun unlinking(linkId: String): Boolean = linkId in unlinking

    override suspend fun store(credentials: LinkCredentials) {
        storing?.await()
        failure?.let { throw it }
        stored[credentials.linkId] = credentials.key
    }

    override suspend fun discard(linkId: String) {
        stored.remove(linkId)
        discarded += linkId
    }
}

/** Carries what the watch shows to the phone's prompt, as the user would; [edit] changes it on the way. */
class Relay(
    var edit: (String) -> String = { it },
) {
    private val shown = Channel<String>(Channel.UNLIMITED)
    val seen = mutableListOf<String>()
    val methods = mutableListOf<PairingMethod>()

    fun show(text: String) {
        seen += text
        shown.trySend(text)
    }

    suspend fun proof(method: PairingMethod): String {
        methods += method
        return edit(shown.receive())
    }
}

class EditedConnection(
    private val inner: LinkConnection,
    private val edit: (ByteArray) -> ByteArray,
) : LinkConnection {
    override val input: LinkInput = inner.input
    override val output: LinkOutput =
        object : LinkOutput {
            override suspend fun write(bytes: ByteArray) = inner.output.write(edit(bytes))
        }

    override fun close() = inner.close()
}

/** A phone and a watch over loopback; [watchSide] and [phoneSide] may rewrite each frame either one writes. */
class Rig(
    scope: TestScope,
    phoneVersions: VersionRange = currentLinkVersions,
    watchVersions: VersionRange = currentLinkVersions,
    watchSeed: Int = nextSeed(),
    phoneSeed: Int = nextSeed(),
    private val watchSide: (ByteArray) -> ByteArray = { it },
    private val phoneSide: (ByteArray) -> ByteArray = { it },
) {
    val loopback = LoopbackTransport()
    val handler = FakeHandler()
    val keys = MemoryKeys()
    val server = LinkServer(handler, keys, FixedEntropy(phoneSeed), phoneVersions, EmptyCoroutineContext)
    val transport =
        object : LinkTransport {
            override suspend fun open(): LinkConnection = EditedConnection(loopback.open(), watchSide)
        }
    val client = LinkClient(transport, FixedEntropy(watchSeed), watchVersions, EmptyCoroutineContext)
    val outcomes = Channel<LinkFailure?>(Channel.UNLIMITED)
    val relay = Relay()

    init {
        scope.backgroundScope.launch {
            for (connection in loopback.incoming) launch { outcomes.send(server.serve(EditedConnection(connection, phoneSide))) }
        }
    }

    fun openPairing(): PairingWindow = server.openPairing(relay::proof)

    suspend fun pairWatch(method: PairingMethod = PairingMethod.QR_CODE): LinkCredentials = client.pair(method, relay::show)

    suspend fun pair(method: PairingMethod = PairingMethod.QR_CODE): LinkCredentials {
        openPairing()
        return pairWatch(method)
    }
}

fun frameOf(payload: ByteArray): ByteArray = byteArrayOf((payload.size shr 8).toByte(), payload.size.toByte()) + payload

/** Rewrites the body of every plaintext frame of [type]. */
fun editBody(
    type: String,
    edit: (JsonObject) -> JsonObject,
): (ByteArray) -> ByteArray =
    { frame ->
        val payload = frame.copyOfRange(2, frame.size)
        val root = if (payload.first() == '{'.code.toByte()) Json.parseToJsonElement(payload.decodeToString()).jsonObject else null
        if (root?.get("t")?.jsonPrimitive?.content == type) {
            frameOf(JsonObject(root + ("b" to edit(root.getValue("b").jsonObject))).toString().encodeToByteArray())
        } else {
            frame
        }
    }

fun flip(field: String): (JsonObject) -> JsonObject =
    { body ->
        val bytes = Base64.decode(body.getValue(field).jsonPrimitive.content)
        bytes[0] = bytes[0] xor 1
        JsonObject(body + (field to JsonPrimitive(Base64.encode(bytes))))
    }

fun replace(
    field: String,
    bytes: ByteArray,
): (JsonObject) -> JsonObject = { body -> JsonObject(body + (field to JsonPrimitive(Base64.encode(bytes)))) }

fun ByteArray.hex(): String = toHex()

fun String.unhex(): ByteArray = chunked(2).map { it.toInt(16).toByte() }.toByteArray()

private val prime = BigInteger("ffffffff00000001000000000000000000000000ffffffffffffffffffffffff", 16)
private val generator =
    BigInteger("6b17d1f2e12c4247f8bce6e563a440f277037d812deb33a0f4a13945d898c296", 16) to
        BigInteger("4fe342e2fe1a7f9b8ee7eb4a7c0f9e162bce33576b315ececbb6406837bf51f5", 16)

private fun add(
    p: Pair<BigInteger, BigInteger>?,
    q: Pair<BigInteger, BigInteger>?,
): Pair<BigInteger, BigInteger>? {
    if (p == null || q == null) return p ?: q
    if (p.first == q.first && (p.second + q.second).mod(prime) == BigInteger.ZERO) return null
    val slope =
        if (p == q) {
            (BigInteger.valueOf(3) * p.first * p.first - BigInteger.valueOf(3)) * (BigInteger.TWO * p.second).modInverse(prime)
        } else {
            (q.second - p.second) * (q.first - p.first).modInverse(prime)
        }.mod(prime)
    val x = (slope * slope - p.first - q.first).mod(prime)
    return x to (slope * (p.first - x) - p.second).mod(prime)
}

/** The uncompressed public point for [scalar], worked out here because the JDK can't derive it from a private key. */
fun p256Public(scalar: ByteArray): ByteArray {
    var result: Pair<BigInteger, BigInteger>? = null
    var addend: Pair<BigInteger, BigInteger>? = generator
    val k = BigInteger(1, scalar)
    for (bit in 0 until k.bitLength()) {
        if (k.testBit(bit)) result = add(result, addend)
        addend = add(addend, addend)
    }
    val point = checkNotNull(result)

    fun coordinate(value: BigInteger) =
        value
            .toByteArray()
            .takeLast(32)
            .toByteArray()
            .let { ByteArray(32 - it.size) + it }
    return byteArrayOf(4) + coordinate(point.first) + coordinate(point.second)
}

fun testKeyPair(scalar: ByteArray): LinkKeyPair = p256KeyPair(scalar, p256Public(scalar))

/** Seals hand-made envelopes in one direction, keeping its own sequence numbers. */
internal class RawSender(
    private val output: LinkOutput,
    private val key: ByteArray,
    private val direction: Int,
) {
    private var sequence = 0L

    fun frame(
        json: String,
        at: Long = sequence++,
    ): ByteArray = frameOf(seal(key, gcmNonce(direction, at), json.encodeToByteArray()))

    suspend fun send(json: String) = output.write(frame(json))

    suspend fun send(
        id: Int,
        message: LinkMessage,
    ) = send(encodeEnvelope(id, message).decodeToString())
}

/** Both ends of a session with fixed keys, skipping the handshake. */
internal class SecurePair private constructor(
    val watchConnection: LinkConnection,
    val phoneConnection: LinkConnection,
) {
    private val toPhone = intBytes(nextSeed()) + ByteArray(KEY_BYTES - Int.SIZE_BYTES)
    private val toWatch = intBytes(nextSeed()) + ByteArray(KEY_BYTES - Int.SIZE_BYTES)
    val watch = SecureChannel(PlainChannel(watchConnection), toPhone, toWatch, WATCH_TO_PHONE)
    val phone = SecureChannel(PlainChannel(phoneConnection), toWatch, toPhone, PHONE_TO_WATCH)
    val rawToWatch = RawSender(phoneConnection.output, toWatch, PHONE_TO_WATCH)
    val rawToPhone = RawSender(watchConnection.output, toPhone, WATCH_TO_PHONE)

    companion object {
        suspend fun open(): SecurePair {
            val loopback = LoopbackTransport()
            val watch = loopback.open()
            return SecurePair(watch, loopback.incoming.receive())
        }
    }
}

/** How [block] failed, checking in virtual time that it took [ms] to do so. */
suspend fun TestScope.failureAfter(
    ms: Long,
    block: suspend () -> Unit,
): LinkFailure {
    val outcome =
        async {
            try {
                block()
                null
            } catch (e: LinkException) {
                e.failure
            }
        }
    delay(ms - 1)
    assertTrue(outcome.isActive, "ended before $ms ms")
    return withTimeout(2) { outcome.await() } ?: fail("never failed")
}
