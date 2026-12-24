package app.tandemforactual.watch.link

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext

/** One side's pairing contribution: its public point and nonce. */
internal class PairingShare(
    val key: ByteArray,
    val nonce: ByteArray,
)

/** What both sides derive once the commitment is open and the QR secret or the code's J-PAKE key is known. */
internal class PairingSecrets(
    val linkKey: ByteArray,
    private val confirmKey: ByteArray,
    private val transcript: ByteArray,
) {
    fun confirmation(label: String): ByteArray = hmac(confirmKey, label.encodeToByteArray() + transcript)
}

/** The watch's commitment to its ECDH point, nonce and ML-KEM public key. */
internal fun pairingCommit(
    share: PairingShare,
    kemKey: ByteArray,
): ByteArray = sha256(COMMIT_LABEL.encodeToByteArray() + share.key + share.nonce + kemKey)

/** A fresh code for the watch to show, [CODE_LENGTH] symbols of [CODE_ALPHABET]. */
internal fun randomCode(entropy: LinkEntropy): String {
    val bytes = entropy.nextBytes(CODE_BYTES)
    val value = bytes.fold(0L) { total, byte -> (total shl Byte.SIZE_BITS) or (byte.toLong() and BYTE_MASK.toLong()) }
    return String(
        CharArray(CODE_LENGTH) {
            CODE_ALPHABET[(value shr (CODE_SYMBOL_BITS * (CODE_LENGTH - 1 - it))).toInt() and CODE_SYMBOL_MASK]
        },
    )
}

/** [typed] as the code it was meant to be: any case, without spaces or dashes, with lookalike letters read as digits. */
internal fun typedCode(typed: String): String =
    typed
        .uppercase()
        .filterNot { it in CODE_SEPARATORS }
        .map { CODE_LOOKALIKES[it] ?: it }
        .joinToString("")

internal fun isCode(text: String): Boolean = text.length == CODE_LENGTH && text.all { it in CODE_ALPHABET }

/** The code [typed] stands for, read as [typedCode] does, or null unless it is a whole code. */
fun pairingCode(typed: String): String? = typedCode(typed).takeIf(::isCode)

/**
 * Keys from [exchanged], the ECDH secret followed by the ML-KEM secret, and [proof], salted with a transcript of
 * everything both sides said: the method, the offered range, the commitment, the ML-KEM key and ciphertext, the chosen
 * version, both shares and the link id. [proof] is the QR code's secret or the J-PAKE keying material of the typed code,
 * so only a side that knows the secret or the code can confirm.
 */
internal fun pairingSecrets(
    exchanged: ByteArray,
    hello: PairHello,
    offer: PairKey,
    watch: PairingShare,
    proof: ByteArray,
): PairingSecrets {
    val versions = hello.versions.fold(intBytes(offer.version)) { bytes, offered -> bytes + intBytes(offered) }
    val transcript =
        sha256(
            PAIR_TRANSCRIPT_LABEL.encodeToByteArray() + hello.method.id + versions + hello.commit + hello.kemKey + offer.ciphertext +
                watch.key + offer.key + watch.nonce + offer.nonce + offer.linkId.encodeToByteArray(),
        )
    val none = ByteArray(0)
    return PairingSecrets(
        linkKey = hkdf(exchanged + proof, transcript, LINK_KEY_LABEL, none),
        confirmKey = hkdf(exchanged + proof, transcript, CONFIRM_KEY_LABEL, none),
        transcript = transcript,
    )
}

/**
 * The watch's half of pairing: commit, learn the phone's share, reveal, [show] the QR code or the code, and confirm. It
 * keeps the link only once the phone's confirmation proves the phone knows the QR secret or the code.
 */
internal suspend fun PlainChannel.watchPairing(
    environment: PairingEnvironment,
    versions: VersionRange,
    method: PairingMethod,
    show: (String) -> Unit,
): LinkCredentials {
    val keyPair = environment.entropy.newKeyPair()
    val kem = newKemKeyPair(environment.entropy)
    val own = PairingShare(keyPair.publicKey, environment.entropy.nextBytes(NONCE_BYTES))
    val hello = PairHello(versions.toList(), pairingCommit(own, kem.publicKey), method, kem.publicKey)
    send(hello)
    val offer = timed(HANDSHAKE_TIMEOUT_MS) { expect { it as? PairKey } }
    if (offer.version !in versions.min..versions.max) linkFailure(LinkFailure.MALFORMED)
    send(PairReveal(own.key, own.nonce))
    val proof =
        when (method) {
            PairingMethod.QR_CODE -> {
                PairingQr(
                    environment.entropy.nextBytes(PAIRING_SECRET_BYTES),
                    hello.commit,
                ).also { show(it.encode()) }.secret
            }

            PairingMethod.TYPED_CODE -> {
                watchCodeKey(environment, show)
            }
        }
    val exchanged = sharedSecret(keyPair, offer.key) + kem.decapsulate(offer.ciphertext)
    val secrets = pairingSecrets(exchanged, hello, offer, own, proof)
    send(PairConfirm(secrets.confirmation(WATCH_CONFIRM_LABEL)))
    val answer = timed(PAIRING_PROOF_TIMEOUT_MS) { expect { it as? PairConfirm } }
    if (!answer.mac.sameAs(secrets.confirmation(PHONE_CONFIRM_LABEL))) linkFailure(LinkFailure.AUTHENTICATION)
    return LinkCredentials(offer.linkId, secrets.linkKey)
}

private suspend fun PlainChannel.watchCodeKey(
    environment: PairingEnvironment,
    show: (String) -> Unit,
): ByteArray {
    val code = randomCode(environment.entropy)
    val pake = Pake(PAKE_WATCH_ID, PAKE_PHONE_ID, code, environment)
    show(code)
    send(pake.round1())
    val first = timed(PAIRING_PROOF_TIMEOUT_MS) { expect { it as? PakeRound1 } }
    val second = timed(HANDSHAKE_TIMEOUT_MS) { expect { it as? PakeRound2 } }
    send(pake.round2(first))
    return pake.key(second)
}

/**
 * The phone's half: offer a share and a new link id, check the watch's commitment, take the user's [proof], check the
 * watch's confirmation, [keep] the link, and only then confirm back, [discard]ing the link again if that can't be sent. A watch that hangs up while the user is asked
 * ends the attempt at once, so the window is free for its next one.
 */
internal suspend fun PlainChannel.phonePairing(
    hello: PairHello,
    version: Int,
    environment: PairingEnvironment,
    proof: suspend (PairingMethod) -> String?,
    keep: suspend (LinkCredentials) -> Unit,
    discard: suspend (LinkCredentials) -> Unit,
) {
    val keyPair = environment.entropy.newKeyPair()
    val kem = encapsulate(hello.kemKey, environment.entropy)
    val own = PairingShare(keyPair.publicKey, environment.entropy.nextBytes(NONCE_BYTES))
    val offer = PairKey(version, own.key, own.nonce, environment.entropy.nextBytes(LINK_ID_BYTES).toHex(), kem.ciphertext)
    send(offer)
    val reveal = timed(HANDSHAKE_TIMEOUT_MS) { expect { it as? PairReveal } }
    val watch = PairingShare(reveal.key, reveal.nonce)
    if (!pairingCommit(watch, hello.kemKey).sameAs(hello.commit)) linkFailure(LinkFailure.AUTHENTICATION)
    val reading = readAhead(currentCoroutineContext())
    try {
        val ask =
            suspend {
                val given = whileOpen { timed(PAIRING_PROMPT_TIMEOUT_MS) { proof(hello.method).orEmpty() } }
                given.ifEmpty { linkFailure(LinkFailure.REJECTED) }
            }
        val given =
            when (hello.method) {
                PairingMethod.QR_CODE -> decodePairingQr(ask())?.takeIf { it.commit.sameAs(hello.commit) }?.secret
                PairingMethod.TYPED_CODE -> phoneCodeKey(environment, ask)
            } ?: linkFailure(LinkFailure.AUTHENTICATION)
        val secrets = pairingSecrets(sharedSecret(keyPair, watch.key) + kem.secret, hello, offer, watch, given)
        val answer = timed(HANDSHAKE_TIMEOUT_MS) { expect { it as? PairConfirm } }
        if (!answer.mac.sameAs(secrets.confirmation(WATCH_CONFIRM_LABEL))) linkFailure(LinkFailure.AUTHENTICATION)
        val credentials = LinkCredentials(offer.linkId, secrets.linkKey)
        keep(credentials)
        confirmOrDiscard(credentials, PairConfirm(secrets.confirmation(PHONE_CONFIRM_LABEL)), discard)
    } finally {
        reading.cancel()
    }
}

/** Sends [confirm] and keeps the link only if it went out: a link the watch never heard of is [discard]ed again. */
private suspend fun PlainChannel.confirmOrDiscard(
    credentials: LinkCredentials,
    confirm: PairConfirm,
    discard: suspend (LinkCredentials) -> Unit,
) {
    var sent = false
    try {
        send(confirm)
        sent = true
    } finally {
        if (!sent) withContext(NonCancellable) { discard(credentials) }
    }
}

private suspend fun PlainChannel.phoneCodeKey(
    environment: PairingEnvironment,
    ask: suspend () -> String,
): ByteArray? {
    val first = timed(HANDSHAKE_TIMEOUT_MS) { expect { it as? PakeRound1 } }
    val code = typedCode(ask()).takeIf { isCode(it) } ?: return null
    val pake = Pake(PAKE_PHONE_ID, PAKE_WATCH_ID, code, environment)
    send(pake.round1())
    send(pake.round2(first))
    return pake.key(timed(HANDSHAKE_TIMEOUT_MS) { expect { it as? PakeRound2 } })
}
