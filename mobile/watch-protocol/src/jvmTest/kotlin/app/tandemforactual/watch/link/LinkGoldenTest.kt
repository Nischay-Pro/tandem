package app.tandemforactual.watch.link

import kotlin.coroutines.EmptyCoroutineContext
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonPrimitive
import org.bouncycastle.crypto.agreement.jpake.JPAKEPrimeOrderGroups

/** Pins every derived value for fixed keys and nonces, so a change to any label, order or size shows up here. */
class LinkGoldenTest {
    private val watchKeys = testKeyPair(ByteArray(32) { if (it == 0) 1 else it.toByte() })
    private val phoneKeys = testKeyPair(ByteArray(32) { if (it == 0) 1 else (it * 3).toByte() })
    private val watchShare = PairingShare(watchKeys.publicKey, ByteArray(NONCE_BYTES) { 0x11 })
    private val phoneShare = PairingShare(phoneKeys.publicKey, ByteArray(NONCE_BYTES) { 0x22 })
    private val linkId = "00112233445566778899aabbccddeeff"
    private val kemKey = ByteArray(KEM_PUBLIC_KEY_BYTES) { 0x55 }
    private val ciphertext = ByteArray(KEM_CIPHERTEXT_BYTES) { 0x66 }
    private val kemSecret = ByteArray(KEY_BYTES) { 0x77 }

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
        val exchanged = shared + kemSecret
        val offer = PairKey(LINK_VERSION, phoneShare.key, phoneShare.nonce, linkId, ciphertext)
        val scanned = PairingQr(ByteArray(PAIRING_SECRET_BYTES) { 0x33 }, pairingCommit(watchShare, kemKey))
        val byQr =
            pairingSecrets(
                exchanged,
                PairHello(listOf(1, 1), scanned.commit, PairingMethod.QR_CODE, kemKey),
                offer,
                watchShare,
                scanned.secret,
            )
        val byCode =
            pairingSecrets(
                exchanged,
                PairHello(listOf(1, 1), scanned.commit, PairingMethod.TYPED_CODE, kemKey),
                offer,
                watchShare,
                ByteArray(PAKE_NUMBER_BYTES) { 0x44 },
            )

        assertContentEquals(shared, sharedSecret(phoneKeys, watchKeys.publicKey))
        assertEquals(
            "045409addd535bac6cf2df1a6ecfc913b28fc6c8f05616a217067269799d2a2b9a3600a2f038d7e1917dcefe1606b3f46a177c31c65caf2207b5b787d6c4ee1d6f",
            watchKeys.publicKey.hex(),
        )
        assertEquals("ba1ce574bef3fdfaae6722325a6a4cdbca04348e491b95f725d609533097d63e", scanned.commit.hex())
        assertEquals(
            "tandemlink:1.MzMzMzMzMzMzMzMzMzMzMzMzMzMzMzMzMzMzMzMzMzM.uhzldL7z_fquZyIyWmpM28oENI5JG5X3JdYJUzCX1j4",
            scanned.encode(),
        )
        assertEquals("441591bb2fd65bba4202fc6fb2e9c904bfbdec4e91fcae6a643ea30f48e931a4", byQr.linkKey.hex())
        assertEquals("02e5088524124308830b482e1275220b480c1812a7d792bd33146621acb727fd", byQr.confirmation(WATCH_CONFIRM_LABEL).hex())
        assertEquals("c3c0171559317a6b5068e6a9152748bc1b9f202019b626713dd2d2219877244e", byQr.confirmation(PHONE_CONFIRM_LABEL).hex())
        assertEquals("cde3a813a44a83bee6ea81595e911f6568f7301783a88c9bbe20454ff94c987e", byCode.linkKey.hex())
        assertEquals("6bf21105c2df0e4b69708c60f553925c41b3ad8abef1ef353f61b613462fa0fb", byCode.confirmation(WATCH_CONFIRM_LABEL).hex())
        assertEquals("9e6d28b6da43e2834814ad5e9702fc1bb8e175ed19e1ea2050165b2a263ac095", byCode.confirmation(PHONE_CONFIRM_LABEL).hex())
    }

    @Test
    fun theQrPayloadReadsBackOnlyExactly() {
        val qr = PairingQr(ByteArray(PAIRING_SECRET_BYTES) { it.toByte() }, ByteArray(SHA256_BYTES) { (0xff - it).toByte() })
        val text = qr.encode()
        val decoded = assertNotNull(decodePairingQr(text))
        val fields = text.removePrefix(PAIRING_QR_HEADER).split(PAIRING_QR_SEPARATOR)

        assertEquals("tandemlink:1.AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8.__79_Pv6-fj39vX08_Lx8O_u7ezr6uno5-bl5OPi4eA", text)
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
            "$PAIRING_QR_HEADER${fields[0].dropLast(2)}$PAIRING_QR_SEPARATOR${fields[1]}",
            "$PAIRING_QR_HEADER${fields[0]}",
            "$PAIRING_QR_HEADER${fields[0]}+$PAIRING_QR_SEPARATOR${fields[1]}",
            "$PAIRING_QR_HEADER${fields[0]}$PAIRING_QR_SEPARATOR${fields[1]}$PAIRING_QR_SEPARATOR${fields[1]}",
        ).forEach {
            assertNull(decodePairingQr(it), it)
            assertFalse(isPairingQr(it), it)
        }
        assertTrue(isPairingQr(text))
        assertFailsWith<IllegalArgumentException> { PairingQr(ByteArray(1), qr.commit) }
    }

    @Test
    fun theCodeUsesEveryLetterOfItsAlphabetOnce() {
        assertEquals(1 shl CODE_SYMBOL_BITS, CODE_ALPHABET.toSet().size)
        assertEquals(CODE_LENGTH * CODE_SYMBOL_BITS, CODE_BYTES * Byte.SIZE_BITS)
        assertEquals("01ABC1XZ", typedCode(" oIabc-lxz "))
        assertEquals("ABCDEFGH", typedCode("abcd efgh"))
        assertEquals("01ABC1XZ", pairingCode(" oIab-c1xz "))
        assertNull(pairingCode("ABCD EFG"))
        assertNull(pairingCode("ABCD EFGU"))
    }

    @Test
    fun theCodeExchangeIsPinnedForFixedEntropy() =
        runTest {
            val watch = Pake(PAKE_WATCH_ID, PAKE_PHONE_ID, "7K3M9QXD", PairingEnvironment(FixedEntropy(7), EmptyCoroutineContext))
            val phone = Pake(PAKE_PHONE_ID, PAKE_WATCH_ID, "7K3M9QXD", PairingEnvironment(FixedEntropy(8), EmptyCoroutineContext))
            val (watchFirst, phoneFirst) = watch.round1() to phone.round1()
            val (watchSecond, phoneSecond) = watch.round2(phoneFirst) to phone.round2(watchFirst)
            val key = watch.key(phoneSecond)

            assertContentEquals(key, phone.key(watchSecond))
            assertEquals(PAKE_NUMBER_BYTES, key.size)
            assertEquals("a7ea58b6e2dab97b11112e23943897858cf5daaf7247997bc2e1279cfe982c7f", sha256(watchFirst.gx1).hex())
            assertEquals("205f2e9804b82ca6208dcffff1a7ecb22fb8a407b6835397354c6f7ebeb0b7fd", sha256(key).hex())
            assertEquals("2WC1J6GV", randomCode(FixedEntropy(9)))
            assertEquals(PAKE_GROUP_BITS, JPAKEPrimeOrderGroups.NIST_3072.p.bitLength())
        }

    @Test
    fun theKemIsPinnedForFixedEntropy() {
        val pair = newKemKeyPair(FixedEntropy(10))
        val sealed = encapsulate(pair.publicKey, FixedEntropy(11))
        val tampered = sealed.ciphertext.copyOf().also { it[0] = (it[0] + 1).toByte() }

        assertEquals(KEM_PUBLIC_KEY_BYTES, pair.publicKey.size)
        assertEquals(KEM_CIPHERTEXT_BYTES, sealed.ciphertext.size)
        assertContentEquals(sealed.secret, pair.decapsulate(sealed.ciphertext))
        assertEquals(false, sealed.secret.sameAs(pair.decapsulate(tampered)))
        assertEquals("33aa25350acf65677453d6177282343b3a0b40b8838a3d8f3ed4eca999adbb41", sha256(pair.publicKey).hex())
        assertEquals("de3ef8b5130699ca05b1809d706d921d7fc48bd2f35b4cb173e05b1ea7ca1f4b", sha256(sealed.ciphertext).hex())
        assertEquals("6bf33b07097219f0df3f42ec914717689c77a1c177ac236ff90b545dde3ffc05", sealed.secret.hex())
        assertEquals(
            LinkFailure.MALFORMED,
            assertFailsWith<LinkException> { encapsulate(ByteArray(KEM_PUBLIC_KEY_BYTES) { -1 }, FixedEntropy(11)) }.failure,
        )
    }

    @Test
    fun sessionKeysArePinned() {
        val hello = Hello(listOf(1, 1), linkId, watchShare.nonce, watchShare.key, kemKey)
        val reply = SessionReply(1, phoneShare.key, phoneShare.nonce, ciphertext)
        val keys = sessionKeys(ByteArray(KEY_BYTES) { 5 }, sharedSecret(phoneKeys, watchKeys.publicKey) + kemSecret, hello, reply)

        assertEquals("4d840c50ef8b4fbb01852e18106068481fd55a8cbcbac4e25435e23559f94058", keys.watchToPhone.hex())
        assertEquals("dbe190a1095b84682777a689ca01b0dd3538178e1e66758179ea0be2139bc4e1", keys.phoneToWatch.hex())
        assertEquals("6845b01341bcf6a32278695b9633a3571db55f08b828aad125825fb6f6e681a2", keys.finish(WATCH_FINISH_LABEL).hex())
        assertEquals("c305dd3e6a730742bab918f4296646990c7636631a7bcbcf9860c4fb7bd9c39c", keys.finish(PHONE_FINISH_LABEL).hex())
        assertEquals(
            "cc67ac88ee13a35cd2dccf7c5b888692b39556d1f9",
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
                    "tandemlink:1.Ozw9Pj9AQUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVo.J-VLH515CSpEvEK-U8iQtakTyOnqej5IcYmMRpUrBqI",
                    "535455565758595a5b5c5d5e5f606162",
                    "a8121af5db9d56afd1af2030b5c2b84313acf81a51e19181b625c6177d358a54",
                ),
                pinned[0],
            )
            assertEquals(
                listOf("7CY3TFHZ", "535455565758595a5b5c5d5e5f606162", "219b740d13f4edbea128629932b68abd746f474c4bad158e6913876065e0f139"),
                pinned[1],
            )
        }

    @Test
    fun aWholeSessionIsPinnedForFixedEntropy() =
        runTest {
            val macs = mutableListOf<String>()
            val record = editBody("finished") { body -> body.also { macs += Base64.decode(it.getValue("m").jsonPrimitive.content).hex() } }
            val rig = Rig(this, watchSeed = 1, phoneSeed = 2, watchSide = record)
            val credentials = rig.pair()
            rig.outcomes.receive()

            rig.client.connect(credentials) { summary(null) }

            assertEquals(listOf("6c8b835d065e3912a67e72b61ca0c13c1891c03ab5505566d6c196601ebce2af"), macs)
        }

    @Test
    fun sessionKeysChangeWithTheKemSecretAlone() {
        val hello = Hello(listOf(1, 1), linkId, watchShare.nonce, watchShare.key, kemKey)
        val reply = SessionReply(1, phoneShare.key, phoneShare.nonce, ciphertext)
        val shared = sharedSecret(phoneKeys, watchKeys.publicKey)
        val keys = listOf(kemSecret, ByteArray(KEY_BYTES)).map { sessionKeys(ByteArray(KEY_BYTES) { 5 }, shared + it, hello, reply) }

        assertEquals(false, keys[0].watchToPhone.sameAs(keys[1].watchToPhone))
        assertEquals(false, keys[0].phoneToWatch.sameAs(keys[1].phoneToWatch))
        assertEquals(false, keys[0].finish(WATCH_FINISH_LABEL).sameAs(keys[1].finish(WATCH_FINISH_LABEL)))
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
