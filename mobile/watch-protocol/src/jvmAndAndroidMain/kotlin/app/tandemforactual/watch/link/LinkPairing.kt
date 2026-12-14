package app.tandemforactual.watch.link

/** One side's pairing contribution: its public point and nonce. */
internal class PairingShare(
    val key: ByteArray,
    val nonce: ByteArray,
)

/** What both sides derive once the commitment is open: the code to compare, the link key and the confirmation MACs. */
internal class PairingSecrets(
    val code: String,
    val linkKey: ByteArray,
    private val confirmKey: ByteArray,
    private val transcript: ByteArray,
) {
    fun confirmation(label: String): ByteArray = hmac(confirmKey, label.encodeToByteArray() + transcript)
}

internal fun pairingCommit(share: PairingShare): ByteArray = sha256(COMMIT_LABEL.encodeToByteArray() + share.key + share.nonce)

internal fun pairingCode(
    watch: PairingShare,
    phone: PairingShare,
): String {
    val hash = sha256(CODE_LABEL.encodeToByteArray() + watch.key + phone.key + watch.nonce + phone.nonce)
    val value = (0 until CODE_HASH_BYTES).fold(0L) { total, i -> (total shl Byte.SIZE_BITS) or (hash[i].toLong() and BYTE_MASK.toLong()) }
    return (value % CODE_MODULUS).toString().padStart(CODE_MODULUS.toString().length - 1, '0')
}

/** Secrets bound to everything both sides said: the offered range, the commitment, the chosen version and the link id. */
internal fun pairingSecrets(
    shared: ByteArray,
    hello: PairHello,
    offer: PairKey,
    watch: PairingShare,
): PairingSecrets {
    val phone = PairingShare(offer.key, offer.nonce)
    val salt = watch.nonce + phone.nonce
    val keys = watch.key + phone.key
    val versions = hello.versions.fold(intBytes(offer.version)) { bytes, offered -> bytes + intBytes(offered) }
    val transcript =
        sha256(
            PAIR_TRANSCRIPT_LABEL.encodeToByteArray() + versions + hello.commit + keys + salt + offer.linkId.encodeToByteArray(),
        )
    return PairingSecrets(
        code = pairingCode(watch, phone),
        linkKey = hkdf(shared, salt, LINK_KEY_LABEL, keys),
        confirmKey = hkdf(shared, salt, CONFIRM_KEY_LABEL, keys),
        transcript = transcript,
    )
}

/** The watch's half of pairing: commit, learn the phone's share, reveal, then confirm the code both ways. */
internal suspend fun watchPairing(
    channel: PlainChannel,
    entropy: LinkEntropy,
    versions: VersionRange,
    confirm: suspend (String) -> Boolean,
): LinkCredentials {
    val keyPair = entropy.newKeyPair()
    val own = PairingShare(keyPair.publicKey, entropy.nextBytes(NONCE_BYTES))
    val hello = PairHello(versions.toList(), pairingCommit(own))
    channel.send(hello)
    val offer = timed(HANDSHAKE_TIMEOUT_MS) { channel.expect { it as? PairKey } }
    if (offer.version !in versions.min..versions.max) linkFailure(LinkFailure.MALFORMED)
    channel.send(PairReveal(own.key, own.nonce))
    val secrets = pairingSecrets(sharedSecret(keyPair, offer.key), hello, offer, own)
    if (!timed(PAIRING_CONFIRM_TIMEOUT_MS) { confirm(secrets.code) }) linkFailure(LinkFailure.REJECTED)
    channel.send(PairConfirm(secrets.confirmation(WATCH_CONFIRM_LABEL)))
    val answer = timed(PAIRING_CONFIRM_TIMEOUT_MS) { channel.expect { it as? PairConfirm } }
    if (!answer.mac.sameAs(secrets.confirmation(PHONE_CONFIRM_LABEL))) linkFailure(LinkFailure.AUTHENTICATION)
    return LinkCredentials(offer.linkId, secrets.linkKey)
}

/** The phone's half: offer a share and a new link id, check the watch's commitment, then confirm the code both ways. */
internal suspend fun phonePairing(
    channel: PlainChannel,
    hello: PairHello,
    version: Int,
    entropy: LinkEntropy,
    approve: suspend (String) -> Boolean,
): LinkCredentials {
    val keyPair = entropy.newKeyPair()
    val own = PairingShare(keyPair.publicKey, entropy.nextBytes(NONCE_BYTES))
    val linkId = entropy.nextBytes(LINK_ID_BYTES).toHex()
    val offer = PairKey(version, own.key, own.nonce, linkId)
    channel.send(offer)
    val reveal = timed(HANDSHAKE_TIMEOUT_MS) { channel.expect { it as? PairReveal } }
    val watch = PairingShare(reveal.key, reveal.nonce)
    if (!pairingCommit(watch).sameAs(hello.commit)) linkFailure(LinkFailure.AUTHENTICATION)
    val secrets = pairingSecrets(sharedSecret(keyPair, watch.key), hello, offer, watch)
    if (!timed(PAIRING_CONFIRM_TIMEOUT_MS) { approve(secrets.code) }) linkFailure(LinkFailure.REJECTED)
    channel.send(PairConfirm(secrets.confirmation(PHONE_CONFIRM_LABEL)))
    val answer = timed(PAIRING_CONFIRM_TIMEOUT_MS) { channel.expect { it as? PairConfirm } }
    if (!answer.mac.sameAs(secrets.confirmation(WATCH_CONFIRM_LABEL))) linkFailure(LinkFailure.AUTHENTICATION)
    return LinkCredentials(linkId, secrets.linkKey)
}
