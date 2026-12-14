package app.tandemforactual.watch.link

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

/** Pins every derived value for fixed keys and nonces, so a change to any label, order or size shows up here. */
class LinkGoldenTest {
    private val watchKeys = testKeyPair(ByteArray(32) { if (it == 0) 1 else it.toByte() })
    private val phoneKeys = testKeyPair(ByteArray(32) { if (it == 0) 1 else (it * 3).toByte() })
    private val watchShare = PairingShare(watchKeys.publicKey, ByteArray(NONCE_BYTES) { 0x11 })
    private val phoneShare = PairingShare(phoneKeys.publicKey, ByteArray(NONCE_BYTES) { 0x22 })
    private val linkId = "00112233445566778899aabbccddeeff"

    @Test
    fun hkdfAndHmacMatchTheirRfcVectors() {
        val okm = hkdf(ByteArray(22) { 0x0b }, ByteArray(13) { it.toByte() }, "", ByteArray(10) { (0xf0 + it).toByte() })
        val tag = hmac(ByteArray(20) { 0x0b }, "Hi There".encodeToByteArray())

        assertEquals("3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf", okm.hex())
        assertEquals("b0344c61d8db38535ca8afceaf0bf12b881dc200c9833da726e9376c2e32cff7", tag.hex())
    }

    @Test
    fun pairingValuesArePinned() {
        val shared = sharedSecret(watchKeys, phoneKeys.publicKey)
        val hello = PairHello(listOf(1, 1), pairingCommit(watchShare))
        val offer = PairKey(LINK_VERSION, phoneShare.key, phoneShare.nonce, linkId)
        val secrets = pairingSecrets(shared, hello, offer, watchShare)

        assertContentEquals(shared, sharedSecret(phoneKeys, watchKeys.publicKey))
        assertEquals(
            "045409addd535bac6cf2df1a6ecfc913b28fc6c8f05616a217067269799d2a2b9a3600a2f038d7e1917dcefe1606b3f46a177c31c65caf2207b5b787d6c4ee1d6f",
            watchKeys.publicKey.hex(),
        )
        assertEquals("2ec112cfb0495bc12a8ce33c5ad4aedd1d641354a6ba1a833858ef7367960898", pairingCommit(watchShare).hex())
        assertEquals("271667", secrets.code)
        assertEquals("3c9259050f2c8dbd51e99be126a4dac81b7ffcf4e04330e4d3ad8d9bb05dcc15", secrets.linkKey.hex())
        assertEquals("db9a1bde8dd6a259a785b7fda97280c690e10b27b2cd1dd97b3f83d581165077", secrets.confirmation(WATCH_CONFIRM_LABEL).hex())
        assertEquals("d4240e88564382b0280861f866242beac4c691c8a70e9d6ba40249bb8c7a90ea", secrets.confirmation(PHONE_CONFIRM_LABEL).hex())
    }

    @Test
    fun sessionKeysArePinned() {
        val hello = Hello(listOf(1, 1), linkId, watchShare.nonce, watchShare.key)
        val keys = sessionKeys(ByteArray(KEY_BYTES) { 5 }, sharedSecret(phoneKeys, watchKeys.publicKey), hello, 1, phoneShare)

        assertEquals("c282a89e3a1f97f41b0ba7904e1a62a5e991044a6e92ac0a88fe7d8f963c569d", keys.watchToPhone.hex())
        assertEquals("ab892a2c6cde230689f1f818b1542a0d0035764e69d9ed4f58ece181694dd4e0", keys.phoneToWatch.hex())
        assertEquals("94a0d3b10ba7f69dde062e81d87c586940f4d8f741eafe3124087321b1d3e54e", keys.finish(WATCH_FINISH_LABEL).hex())
        assertEquals("ca96b8bced888167714928d5c0b82af4b3ec586b35977245da796dff3d4ed6df", keys.finish(PHONE_FINISH_LABEL).hex())
        assertEquals(
            "1e6546bc9f03155c567aa1305afcb0b369160894de",
            seal(keys.watchToPhone, gcmNonce(WATCH_TO_PHONE, 1), "frame".encodeToByteArray()).hex(),
        )
        assertEquals("000000020000000000000102", gcmNonce(PHONE_TO_WATCH, 258).hex())
    }

    @Test
    fun theWholePairingIsPinnedForFixedEntropy() =
        runTest {
            val rig = Rig(this, watchSeed = 1, phoneSeed = 2)
            val codes = mutableListOf<String>()
            rig.server.openPairing {
                codes += it
                true
            }
            val credentials =
                rig.client.pair {
                    codes += it
                    true
                }

            assertEquals(codes[0], codes[1])
            assertEquals("674610", codes[0])
            assertEquals("4c4d4e4f505152535455565758595a5b", credentials.linkId)
            assertEquals("6f7af6168465e68c81e9d15a609d48ea4621415be3b7dc47366576022c8301fd", credentials.key.hex())
            assertContentEquals(credentials.key, rig.keys.stored.getValue(credentials.linkId))
        }

    @Test
    fun aPointOffTheCurveIsMalformed() {
        val offCurve = ByteArray(PUBLIC_KEY_BYTES) { if (it == 0) 4 else 1 }
        assertEquals(LinkFailure.MALFORMED, assertFailsWith<LinkException> { sharedSecret(watchKeys, offCurve) }.failure)
        assertEquals(LinkFailure.MALFORMED, assertFailsWith<LinkException> { sharedSecret(watchKeys, ByteArray(3)) }.failure)
    }

    @Test
    fun systemEntropyGivesFreshKeysAndBytes() {
        val first = SystemLinkEntropy.newKeyPair()
        val second = SystemLinkEntropy.newKeyPair()

        assertEquals(PUBLIC_KEY_BYTES, first.publicKey.size)
        assertContentEquals(sharedSecret(first, second.publicKey), sharedSecret(second, first.publicKey))
        assertEquals(LINK_ID_BYTES, SystemLinkEntropy.nextBytes(LINK_ID_BYTES).size)
        assertEquals(false, SystemLinkEntropy.nextBytes(NONCE_BYTES).sameAs(SystemLinkEntropy.nextBytes(NONCE_BYTES)))
        assertEquals(false, byteArrayOf(1).sameAs(byteArrayOf(1, 2)))
    }
}
