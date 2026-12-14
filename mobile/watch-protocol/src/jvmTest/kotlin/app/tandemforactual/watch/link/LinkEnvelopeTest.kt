package app.tandemforactual.watch.link

import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddResult
import app.tandemforactual.watch.WatchQuickAddStatus
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame

class LinkEnvelopeTest {
    private val key = ByteArray(PUBLIC_KEY_BYTES) { if (it == 0) UNCOMPRESSED_POINT else it.toByte() }
    private val nonce = ByteArray(NONCE_BYTES) { (it + 1).toByte() }
    private val mac = ByteArray(KEY_BYTES) { 9 }
    private val linkId = "0123456789abcdef0123456789abcdef"

    private inline fun <reified T : LinkMessage> roundTrip(message: T): T {
        val envelope = decodeEnvelope(encodeEnvelope(7, message))
        assertEquals(7, envelope.id)
        return assertIs<T>(envelope.message)
    }

    private fun failureOf(text: String): LinkFailure = assertFailsWith<LinkException> { decodeEnvelope(text.encodeToByteArray()) }.failure

    @Test
    fun pairingMessagesRoundTrip() {
        val hello = roundTrip(PairHello(listOf(1, 2), mac, PairingMethod.TYPED_CODE))
        assertEquals(listOf(1, 2), hello.versions)
        assertContentEquals(mac, hello.commit)
        assertEquals(PairingMethod.TYPED_CODE, hello.method)
        val offer = roundTrip(PairKey(1, key, nonce, linkId))
        assertEquals(1, offer.version)
        assertContentEquals(key, offer.key)
        assertContentEquals(nonce, offer.nonce)
        assertEquals(linkId, offer.linkId)
        val reveal = roundTrip(PairReveal(key, nonce))
        assertContentEquals(key, reveal.key)
        assertContentEquals(nonce, reveal.nonce)
        assertContentEquals(mac, roundTrip(PairConfirm(mac)).mac)
    }

    @Test
    fun sessionMessagesRoundTrip() {
        val hello = roundTrip(Hello(listOf(1, 3), linkId, nonce, key))
        assertEquals(listOf(1, 3), hello.versions)
        assertEquals(linkId, hello.linkId)
        assertContentEquals(nonce, hello.nonce)
        assertContentEquals(key, hello.key)
        val reply = roundTrip(HelloReply(2, nonce, key, mac))
        assertEquals(2, reply.version)
        assertContentEquals(nonce, reply.nonce)
        assertContentEquals(key, reply.key)
        assertContentEquals(mac, reply.mac)
        assertContentEquals(mac, roundTrip(Finished(mac)).mac)
        ErrorCode.entries.forEach { assertEquals(it, roundTrip(LinkError(it)).code) }
    }

    @Test
    fun requestsAndAnswersRoundTrip() {
        val entry = WatchQuickAdd("entry", -500, "category", "Café", 3)
        val result = WatchQuickAddResult("entry", WatchQuickAddStatus.REPEATED, "Already added")

        assertContentEquals(mac, roundTrip(SummaryRequest(mac)).since)
        assertNull(roundTrip(SummaryRequest(null)).since)
        assertEquals(entry, roundTrip(QuickAdd(entry)).entry)
        assertContentEquals(mac, roundTrip(Subscribe(mac)).since)
        assertSame(Ping, roundTrip(Ping))
        assertSame(Unlink, roundTrip(Unlink))
        val summary = roundTrip(Summary(summaryNamed("Home"), mac))
        assertEquals("Home", summary.summary?.budgetName)
        assertContentEquals(mac, summary.tag)
        assertNull(roundTrip(Summary(null, mac)).summary)
        assertSame(NotModified, roundTrip(NotModified))
        assertEquals(result, roundTrip(QuickAddResult(result)).result)
        assertSame(Pong, roundTrip(Pong))
    }

    @Test
    fun envelopesAreCompactJson() {
        assertEquals("""{"t":"ping","id":3,"b":{}}""", encodeEnvelope(3, Ping).decodeToString())
        assertEquals("""{"t":"summary_request","id":4,"b":{}}""", encodeEnvelope(4, SummaryRequest(null)).decodeToString())
    }

    @Test
    fun unknownTypesAndFieldsAreIgnored() {
        val future = decodeEnvelope("""{"t":"future","id":9,"b":{"x":1}}""".encodeToByteArray())
        val extra = decodeEnvelope("""{"t":"pong","id":2,"b":{"later":true},"z":0}""".encodeToByteArray())
        val bare = decodeEnvelope("""{"t":"pong"}""".encodeToByteArray())

        assertEquals(9, future.id)
        assertNull(future.message)
        assertSame(Pong, extra.message)
        assertEquals(0, bare.id)
        assertSame(Pong, bare.message)
    }

    @Test
    fun brokenEnvelopesAreMalformed() {
        assertEquals(LinkFailure.MALFORMED, failureOf("not json"))
        assertEquals(LinkFailure.MALFORMED, failureOf("[1]"))
        assertEquals(LinkFailure.MALFORMED, failureOf("""{"id":1}"""))
        assertEquals(LinkFailure.MALFORMED, failureOf("""{"t":5}"""))
        assertEquals(LinkFailure.MALFORMED, failureOf("""{"t":"finished","b":{"m":"%%%"}}"""))
        assertEquals(LinkFailure.MALFORMED, failureOf("""{"t":"pair_reveal","b":{"k":"AAAA","n":"AAAA"}}"""))
        assertEquals(LinkFailure.MALFORMED, failureOf("""{"t":"pair_hello","b":{"v":[2,1],"c":"AAAA","m":"qr"}}"""))
        assertEquals(LinkFailure.MALFORMED, failureOf("""{"t":"pair_hello","b":{"v":[1,1],"c":"AAAA","m":"qr"}}"""))
        assertEquals(LinkFailure.MALFORMED, failureOf("""{"t":"pair_hello","b":{"v":[1,1],"c":"AAAA","m":"compare"}}"""))
        assertEquals(LinkFailure.MALFORMED, failureOf("""{"t":"error","b":{"c":"later"}}"""))
        assertEquals(LinkFailure.MALFORMED, failureOf("""{"t":"ping","b":[]}"""))
    }

    @Test
    fun messagesCheckTheirSizes() {
        assertFailsWith<IllegalArgumentException> { PairKey(1, key, nonce, "not-hex") }
        assertFailsWith<IllegalArgumentException> { Hello(listOf(1, 1), "ABCDEF0123456789ABCDEF0123456789", nonce, key) }
        assertFailsWith<IllegalArgumentException> { HelloReply(1, key, nonce, mac) }
        assertIs<Hello>(roundTrip(Hello(listOf(1, 1), linkId, nonce, key)))
    }
}
