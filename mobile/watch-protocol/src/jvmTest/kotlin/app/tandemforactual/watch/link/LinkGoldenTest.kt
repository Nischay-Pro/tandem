package app.tandemforactual.watch.link

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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
        val offer = PairKey(LINK_VERSION, phoneShare.key, phoneShare.nonce, linkId)
        val code = pairingCode(watchShare, phoneShare)
        val scanned = PairingQr(ByteArray(PAIRING_SECRET_BYTES) { 0x33 }, pairingCommit(watchShare))
        val byQr = pairingSecrets(shared, PairHello(listOf(1, 1), scanned.commit, PairingMethod.QR_CODE), offer, watchShare, scanned.secret)
        val byCode =
            pairingSecrets(
                shared,
                PairHello(listOf(1, 1), scanned.commit, PairingMethod.TYPED_CODE),
                offer,
                watchShare,
                code.encodeToByteArray(),
            )

        assertContentEquals(shared, sharedSecret(phoneKeys, watchKeys.publicKey))
        assertEquals(
            "045409addd535bac6cf2df1a6ecfc913b28fc6c8f05616a217067269799d2a2b9a3600a2f038d7e1917dcefe1606b3f46a177c31c65caf2207b5b787d6c4ee1d6f",
            watchKeys.publicKey.hex(),
        )
        assertEquals("2ec112cfb0495bc12a8ce33c5ad4aedd1d641354a6ba1a833858ef7367960898", scanned.commit.hex())
        assertEquals("tandemlink:1.MzMzMzMzMzMzMzMzMzMzMw.LsESz7BJW8EqjOM8WtSu3R1kE1SmuhqDOFjvc2eWCJg", scanned.encode())
        assertEquals("6MZ3WWZE", code)
        assertEquals("66459aa5a74e0ca1df8dfba0621d8f44a453356692d2526ff00ad105b2d8d99f", byQr.linkKey.hex())
        assertEquals("ec92722e7bef001d2abad5582ac5c2281eb56765cbd55480d7027268023bcbfe", byQr.confirmation(WATCH_CONFIRM_LABEL).hex())
        assertEquals("ac92e41c2c21b03d0f5c88373105e775e6d31b114e5da3119e3c62c717884ef5", byQr.confirmation(PHONE_CONFIRM_LABEL).hex())
        assertEquals("ee18383aa88629e37902bf690227661144d3d5ea666fcf3345510a03b1051e1d", byCode.linkKey.hex())
        assertEquals("7fc2b06806476b04921cb70b641ffb3daa0072190b6eba181cb39847addc5a6c", byCode.confirmation(WATCH_CONFIRM_LABEL).hex())
        assertEquals("1cbc3ea00bcd197ceb233c5ea5b02df015bbe0a93a6fd838f3e74a2879cd73b7", byCode.confirmation(PHONE_CONFIRM_LABEL).hex())
    }

    @Test
    fun theQrPayloadReadsBackOnlyExactly() {
        val qr = PairingQr(ByteArray(PAIRING_SECRET_BYTES) { it.toByte() }, ByteArray(SHA256_BYTES) { (0xff - it).toByte() })
        val text = qr.encode()
        val decoded = assertNotNull(decodePairingQr(text))
        val fields = text.removePrefix(PAIRING_QR_HEADER).split(PAIRING_QR_SEPARATOR)

        assertEquals("tandemlink:1.AAECAwQFBgcICQoLDA0ODw.__79_Pv6-fj39vX08_Lx8O_u7ezr6uno5-bl5OPi4eA", text)
        assertContentEquals(qr.secret, decoded.secret)
        assertContentEquals(qr.commit, decoded.commit)
        listOf(
            "",
            text.uppercase(),
            text.replace("tandemlink:1", "tandemlink:2"),
            text.removePrefix("tandemlink:"),
            "$text.",
            "$text=",
            text.dropLast(1),
            text.dropLast(1) + "B",
            "$PAIRING_QR_HEADER${fields[1]}$PAIRING_QR_SEPARATOR${fields[0]}",
            "$PAIRING_QR_HEADER${fields[0]}",
            "$PAIRING_QR_HEADER${fields[0]}+$PAIRING_QR_SEPARATOR${fields[1]}",
            "$PAIRING_QR_HEADER${fields[0]}$PAIRING_QR_SEPARATOR${fields[1]}$PAIRING_QR_SEPARATOR${fields[1]}",
        ).forEach { assertNull(decodePairingQr(it), it) }
        assertFailsWith<IllegalArgumentException> { PairingQr(ByteArray(1), qr.commit) }
    }

    @Test
    fun theCodeUsesEveryLetterOfItsAlphabetOnce() {
        assertEquals(1 shl CODE_SYMBOL_BITS, CODE_ALPHABET.toSet().size)
        assertEquals(CODE_LENGTH * CODE_SYMBOL_BITS, CODE_HASH_BYTES * Byte.SIZE_BITS)
        assertEquals("01ABC1XZ", typedCode(" oIabc-lxz "))
        assertEquals("ABCDEFGH", typedCode("abcd efgh"))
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
            val pinned =
                PairingMethod.entries.map { method ->
                    val rig = Rig(this, watchSeed = 1, phoneSeed = 2)
                    rig.openPairing()
                    val credentials = rig.pairWatch(method)
                    assertContentEquals(credentials.key, rig.keys.stored.getValue(credentials.linkId))
                    listOf(rig.relay.seen.single(), credentials.linkId, credentials.key.hex())
                }

            assertEquals(
                listOf(
                    "tandemlink:1.LS4vMDEyMzQ1Njc4OTo7PA.jgB9pFbFilYE2RzpMUrK8IMkwXLCV6wbg7k98JTdaww",
                    "4c4d4e4f505152535455565758595a5b",
                    "ae10b50036b954d2c62eaed4a5904052873c4e0c77b02d966622a8e17531bcce",
                ),
                pinned[0],
            )
            assertEquals(
                listOf("KX6WECK0", "4c4d4e4f505152535455565758595a5b", "79a1742c3334bf827b2adb02eb6d5c334802179470751a5402571597986255c6"),
                pinned[1],
            )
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
