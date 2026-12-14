package app.tandemforactual.watch.link

import kotlin.io.encoding.Base64

private val qrBase64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

/** What the watch's QR code carries: a single-use secret and the commitment to its pairing key and nonce. */
internal class PairingQr(
    val secret: ByteArray,
    val commit: ByteArray,
) {
    init {
        require(secret.size == PAIRING_SECRET_BYTES && commit.size == SHA256_BYTES)
    }

    fun encode(): String = PAIRING_QR_HEADER + qrBase64.encode(secret) + PAIRING_QR_SEPARATOR + qrBase64.encode(commit)
}

/** The QR payload in [text], or null unless it is exactly what [PairingQr.encode] writes. */
internal fun decodePairingQr(text: String): PairingQr? {
    val fields = text.takeIf { it.startsWith(PAIRING_QR_HEADER) }?.substring(PAIRING_QR_HEADER.length)?.split(PAIRING_QR_SEPARATOR)
    val secret = fields?.takeIf { it.size == 2 }?.let { qrField(it.first(), PAIRING_SECRET_BYTES) }
    val commit = fields?.let { qrField(it.last(), SHA256_BYTES) }
    return if (secret != null && commit != null) PairingQr(secret, commit) else null
}

/** Whether [text] is a watch's pairing QR code, so a phone can pass over any other code it scans. */
fun isPairingQr(text: String): Boolean = decodePairingQr(text) != null

private fun qrField(
    text: String,
    size: Int,
): ByteArray? {
    val bytes =
        try {
            qrBase64.decode(text)
        } catch (ignored: IllegalArgumentException) {
            null
        }
    return bytes?.takeIf { it.size == size && qrBase64.encode(it) == text }
}
