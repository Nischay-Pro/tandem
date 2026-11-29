package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

/** A certificate a server presented that this device doesn't trust: its host and SHA-256 fingerprint, to check by eye. */
data class PresentedCertificate(
    val host: String,
    val fingerprint: String,
)

/**
 * Self-signed or private certificates the user chose to trust, each only for its own host and recognised by its
 * SHA-256 fingerprint. Every client in the process uses them, background sync included.
 */
object TrustedCertificates {
    /** The app preference trusted certificates are kept under, so background work trusts them too. */
    const val PREFERENCE_KEY = "trustedCertificates"

    private var byHost: Map<String, Set<String>> = emptyMap()
    private var refusalsByHost: Map<String, Int> = emptyMap()

    /** The last certificate refused, so sign-in can offer to trust it. */
    var lastRefused: PresentedCertificate? = null
        private set

    /** Total number of certificate refusals observed in this process. */
    var refusals: Int = 0
        private set

    fun trusts(
        host: String,
        fingerprint: String,
    ): Boolean = fingerprint in byHost[host.lowercase()].orEmpty()

    fun trust(certificate: PresentedCertificate) {
        val host = certificate.host.lowercase()
        byHost = byHost + (host to (byHost[host].orEmpty() + certificate.fingerprint))
    }

    fun forget(host: String) {
        byHost = byHost - host.lowercase()
    }

    internal fun refused(certificate: PresentedCertificate) {
        lastRefused = certificate
        refusals += 1
        val host = certificate.host.lowercase()
        refusalsByHost = refusalsByHost + (host to (refusalsByHost[host] ?: 0) + 1)
    }

    /** How many certificate refusals have occurred for [host], used to classify that host's failed request. */
    internal fun refusalsFor(host: String): Int = refusalsByHost[host.lowercase()] ?: 0

    /** One `host=fingerprint` line per trusted certificate, the form settings keep them in. */
    fun encode(): String =
        byHost
            .flatMap { (host, fingerprints) -> fingerprints.map { "$host=$it" } }
            .sorted()
            .joinToString("\n")

    /** Restores what's trusted from the app's saved [preferences], for work that runs without the app open. */
    fun restoreFrom(preferences: Map<String, String>) = restore(preferences[PREFERENCE_KEY])

    /** Replaces what's trusted with [encoded], skipping lines that aren't `host=fingerprint`. */
    fun restore(encoded: String?) {
        byHost =
            encoded
                .orEmpty()
                .lines()
                .mapNotNull { line ->
                    val (host, fingerprint) = line.split('=', limit = 2).map(String::trim).takeIf { it.size == 2 } ?: return@mapNotNull null
                    (host.lowercase() to fingerprint).takeIf { host.isNotEmpty() && fingerprint.isNotEmpty() }
                }.groupBy({ it.first }, { it.second })
                .mapValues { it.value.toSet() }
    }
}

/** SHA-256 of a certificate's DER bytes as colon-separated uppercase hex, the way browsers show fingerprints. */
fun certificateFingerprint(der: ByteArray): String =
    sha256(der).joinToString(":") {
        it
            .toUByte()
            .toString(16)
            .padStart(2, '0')
            .uppercase()
    }

/** The platform's HTTP engine, also accepting a certificate in [TrustedCertificates] for its own host. */
internal expect fun platformHttpClient(block: HttpClientConfig<*>.() -> Unit): HttpClient
