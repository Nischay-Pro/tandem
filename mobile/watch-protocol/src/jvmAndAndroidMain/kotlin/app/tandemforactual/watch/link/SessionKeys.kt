package app.tandemforactual.watch.link

/** Session keys from the link key and both ephemeral points, bound to everything the hello and its reply said. */
internal class SessionKeys(
    val watchToPhone: ByteArray,
    val phoneToWatch: ByteArray,
    private val finishKey: ByteArray,
    private val transcript: ByteArray,
) {
    fun finish(label: String): ByteArray = hmac(finishKey, label.encodeToByteArray() + transcript)
}

internal fun sessionKeys(
    linkKey: ByteArray,
    shared: ByteArray,
    hello: Hello,
    version: Int,
    phone: PairingShare,
): SessionKeys {
    val versions = hello.versions.fold(intBytes(version)) { bytes, offered -> bytes + intBytes(offered) }
    val transcript =
        sha256(
            SESSION_TRANSCRIPT_LABEL.encodeToByteArray() + versions + hello.linkId.encodeToByteArray() + hello.nonce + hello.key +
                phone.nonce + phone.key,
        )
    val secret = linkKey + shared
    val none = ByteArray(0)
    return SessionKeys(
        watchToPhone = hkdf(secret, transcript, WATCH_TO_PHONE_KEY_LABEL, none),
        phoneToWatch = hkdf(secret, transcript, PHONE_TO_WATCH_KEY_LABEL, none),
        finishKey = hkdf(secret, transcript, FINISH_KEY_LABEL, none),
        transcript = transcript,
    )
}

/** The watch's handshake: hello, check the phone's reply MAC, then send its own. */
internal suspend fun watchHandshake(
    channel: PlainChannel,
    credentials: LinkCredentials,
    entropy: LinkEntropy,
    versions: VersionRange,
): SecureChannel {
    val ephemeral = entropy.newKeyPair()
    val hello = Hello(versions.toList(), credentials.linkId, entropy.nextBytes(NONCE_BYTES), ephemeral.publicKey)
    channel.send(hello)
    val reply = channel.expect { it as? HelloReply }
    if (reply.version !in versions.min..versions.max) linkFailure(LinkFailure.MALFORMED)
    val keys = sessionKeys(credentials.key, sharedSecret(ephemeral, reply.key), hello, reply.version, PairingShare(reply.key, reply.nonce))
    if (!reply.mac.sameAs(keys.finish(PHONE_FINISH_LABEL))) linkFailure(LinkFailure.AUTHENTICATION)
    channel.send(Finished(keys.finish(WATCH_FINISH_LABEL)))
    return SecureChannel(channel, keys.watchToPhone, keys.phoneToWatch, WATCH_TO_PHONE)
}

/** The phone's handshake for a watch whose link key is [linkKey]; the watch's finish MAC proves it holds the same key. */
internal suspend fun phoneHandshake(
    channel: PlainChannel,
    hello: Hello,
    version: Int,
    linkKey: ByteArray,
    entropy: LinkEntropy,
): SecureChannel {
    val ephemeral = entropy.newKeyPair()
    val own = PairingShare(ephemeral.publicKey, entropy.nextBytes(NONCE_BYTES))
    val keys = sessionKeys(linkKey, sharedSecret(ephemeral, hello.key), hello, version, own)
    channel.send(HelloReply(version, own.nonce, own.key, keys.finish(PHONE_FINISH_LABEL)))
    val finished = timed(HANDSHAKE_TIMEOUT_MS) { channel.expect { it as? Finished } }
    if (!finished.mac.sameAs(keys.finish(WATCH_FINISH_LABEL))) linkFailure(LinkFailure.AUTHENTICATION)
    return SecureChannel(channel, keys.phoneToWatch, keys.watchToPhone, PHONE_TO_WATCH)
}
