package app.tandemforactual.watch.link

import java.math.BigInteger
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext
import org.bouncycastle.crypto.CryptoException
import org.bouncycastle.crypto.agreement.jpake.JPAKEParticipant
import org.bouncycastle.crypto.agreement.jpake.JPAKEPrimeOrderGroups
import org.bouncycastle.crypto.agreement.jpake.JPAKERound1Payload
import org.bouncycastle.crypto.agreement.jpake.JPAKERound2Payload
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.util.BigIntegers

/** Where pairing gets its randomness and where it runs the password exchange's slow arithmetic. */
internal class PairingEnvironment(
    val entropy: LinkEntropy,
    val pakeContext: CoroutineContext,
)

/**
 * One side of a J-PAKE exchange over the 3072-bit group, with the typed code as the password. Every check on what the
 * peer sends is the library's own; a value that fails one is malformed.
 */
internal class Pake(
    ownId: String,
    private val peerId: String,
    code: String,
    private val environment: PairingEnvironment,
) {
    private val participant =
        JPAKEParticipant(ownId, code.toCharArray(), JPAKEPrimeOrderGroups.NIST_3072, SHA256Digest(), EntropyRandom(environment.entropy))

    suspend fun round1(): PakeRound1 =
        withContext(environment.pakeContext) {
            val own = participant.createRound1PayloadToSend()
            val (proof1, proof2) = own.knowledgeProofForX1 to own.knowledgeProofForX2
            PakeRound1(own.gx1.bytes(), own.gx2.bytes(), proof1[0].bytes(), proof1[1].bytes(), proof2[0].bytes(), proof2[1].bytes())
        }

    /** Checks the peer's first round, then answers with this side's second. */
    suspend fun round2(peer: PakeRound1): PakeRound2 =
        withContext(environment.pakeContext) {
            val proof1 = arrayOf(peer.gv1.number(), peer.r1.number())
            val proof2 = arrayOf(peer.gv2.number(), peer.r2.number())
            checked {
                participant.validateRound1PayloadReceived(
                    JPAKERound1Payload(peerId, peer.gx1.number(), peer.gx2.number(), proof1, proof2),
                )
            }
            val own = participant.createRound2PayloadToSend()
            PakeRound2(own.a.bytes(), own.knowledgeProofForX2s[0].bytes(), own.knowledgeProofForX2s[1].bytes())
        }

    /** Checks the peer's second round and returns the shared keying material, the same on both sides only if the codes match. */
    suspend fun key(peer: PakeRound2): ByteArray =
        withContext(environment.pakeContext) {
            val proof = arrayOf(peer.gv.number(), peer.r.number())
            checked { participant.validateRound2PayloadReceived(JPAKERound2Payload(peerId, peer.a.number(), proof)) }
            BigIntegers.asUnsignedByteArray(PAKE_NUMBER_BYTES, participant.calculateKeyingMaterial())
        }
}

private fun BigInteger.bytes(): ByteArray = BigIntegers.asUnsignedByteArray(this)

private fun ByteArray.number(): BigInteger = BigInteger(1, this)

private fun checked(validate: () -> Unit) {
    try {
        validate()
    } catch (e: CryptoException) {
        linkFailure(LinkFailure.MALFORMED, e)
    }
}
