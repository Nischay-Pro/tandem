package app.tandemforactual.watch.link

/** One side's pairing contribution: its public point and nonce. */
internal class PairingShare(
    val key: ByteArray,
    val nonce: ByteArray,
)

/** What both sides derive once the commitment is open and the user has shown the phone the watch's QR code or code. */
internal class PairingSecrets(
    val linkKey: ByteArray,
    private val confirmKey: ByteArray,
    private val transcript: ByteArray,
) {
    fun confirmation(label: String): ByteArray = hmac(confirmKey, label.encodeToByteArray() + transcript)
}

internal fun pairingCommit(share: PairingShare): ByteArray = sha256(COMMIT_LABEL.encodeToByteArray() + share.key + share.nonce)

/** The code the watch shows for typing, fixed by both shares once the watch's commitment is open. */
internal fun pairingCode(
    watch: PairingShare,
    phone: PairingShare,
): String {
    val hash = sha256(CODE_LABEL.encodeToByteArray() + watch.key + phone.key + watch.nonce + phone.nonce)
    val value = (0 until CODE_HASH_BYTES).fold(0L) { total, i -> (total shl Byte.SIZE_BITS) or (hash[i].toLong() and BYTE_MASK.toLong()) }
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

/**
 * Secrets bound to everything both sides said: the method, the offered range, the commitment, the chosen version and
 * the link id. [proof] is the QR code's secret or the code, so only a side the user showed it to can confirm.
 */
internal fun pairingSecrets(
    shared: ByteArray,
    hello: PairHello,
    offer: PairKey,
    watch: PairingShare,
    proof: ByteArray,
): PairingSecrets {
    val phone = PairingShare(offer.key, offer.nonce)
    val salt = watch.nonce + phone.nonce
    val keys = watch.key + phone.key
    val versions = hello.versions.fold(intBytes(offer.version)) { bytes, offered -> bytes + intBytes(offered) }
    val transcript =
        sha256(
            PAIR_TRANSCRIPT_LABEL.encodeToByteArray() + intBytes(hello.method.ordinal) + versions + hello.commit + keys + salt +
                offer.linkId.encodeToByteArray(),
        )
    return PairingSecrets(
        linkKey = hkdf(shared + proof, salt, LINK_KEY_LABEL, keys),
        confirmKey = hkdf(shared + proof, salt, CONFIRM_KEY_LABEL, keys),
        transcript = transcript,
    )
}

/**
 * The watch's half of pairing: commit, learn the phone's share, reveal, confirm, then [show] the QR code or the code. It
 * keeps the link only once the phone's confirmation proves the user showed the phone the same thing.
 */
internal suspend fun PlainChannel.watchPairing(
    entropy: LinkEntropy,
    versions: VersionRange,
    method: PairingMethod,
    show: (String) -> Unit,
): LinkCredentials {
    val keyPair = entropy.newKeyPair()
    val own = PairingShare(keyPair.publicKey, entropy.nextBytes(NONCE_BYTES))
    val hello = PairHello(versions.toList(), pairingCommit(own), method)
    send(hello)
    val offer = timed(HANDSHAKE_TIMEOUT_MS) { expect { it as? PairKey } }
    if (offer.version !in versions.min..versions.max) linkFailure(LinkFailure.MALFORMED)
    send(PairReveal(own.key, own.nonce))
    val (shown, proof) =
        when (method) {
            PairingMethod.QR_CODE -> PairingQr(entropy.nextBytes(PAIRING_SECRET_BYTES), hello.commit).let { it.encode() to it.secret }
            PairingMethod.TYPED_CODE -> pairingCode(own, PairingShare(offer.key, offer.nonce)).let { it to it.encodeToByteArray() }
        }
    val secrets = pairingSecrets(sharedSecret(keyPair, offer.key), hello, offer, own, proof)
    send(PairConfirm(secrets.confirmation(WATCH_CONFIRM_LABEL)))
    show(shown)
    val answer = timed(PAIRING_ANSWER_TIMEOUT_MS) { expect { it as? PairConfirm } }
    if (!answer.mac.sameAs(secrets.confirmation(PHONE_CONFIRM_LABEL))) linkFailure(LinkFailure.AUTHENTICATION)
    return LinkCredentials(offer.linkId, secrets.linkKey)
}

/**
 * The phone's half: offer a share and a new link id, check the watch's commitment, take the user's [proof], check the
 * watch's confirmation, [keep] the link, and only then confirm back.
 */
internal suspend fun PlainChannel.phonePairing(
    hello: PairHello,
    version: Int,
    entropy: LinkEntropy,
    proof: suspend (PairingMethod) -> String?,
    keep: suspend (LinkCredentials) -> Unit,
) {
    val keyPair = entropy.newKeyPair()
    val own = PairingShare(keyPair.publicKey, entropy.nextBytes(NONCE_BYTES))
    val offer = PairKey(version, own.key, own.nonce, entropy.nextBytes(LINK_ID_BYTES).toHex())
    send(offer)
    val reveal = timed(HANDSHAKE_TIMEOUT_MS) { expect { it as? PairReveal } }
    val watch = PairingShare(reveal.key, reveal.nonce)
    if (!pairingCommit(watch).sameAs(hello.commit)) linkFailure(LinkFailure.AUTHENTICATION)
    val given = timed(PAIRING_PROOF_TIMEOUT_MS) { proof(hello.method).orEmpty() }.ifEmpty { linkFailure(LinkFailure.REJECTED) }
    val secrets = pairingSecrets(sharedSecret(keyPair, watch.key), hello, offer, watch, provenSecret(hello, given, watch, own))
    val answer = timed(HANDSHAKE_TIMEOUT_MS) { expect { it as? PairConfirm } }
    if (!answer.mac.sameAs(secrets.confirmation(WATCH_CONFIRM_LABEL))) linkFailure(LinkFailure.AUTHENTICATION)
    keep(LinkCredentials(offer.linkId, secrets.linkKey))
    send(PairConfirm(secrets.confirmation(PHONE_CONFIRM_LABEL)))
}

/** The secret behind what the user [given] the phone, once it matches what this watch committed to or showed. */
private fun provenSecret(
    hello: PairHello,
    given: String,
    watch: PairingShare,
    phone: PairingShare,
): ByteArray =
    when (hello.method) {
        PairingMethod.QR_CODE -> {
            decodePairingQr(given)?.takeIf { it.commit.sameAs(hello.commit) }?.secret
        }

        PairingMethod.TYPED_CODE -> {
            pairingCode(watch, phone).encodeToByteArray().takeIf { it.sameAs(typedCode(given).encodeToByteArray()) }
        }
    } ?: linkFailure(LinkFailure.AUTHENTICATION)
