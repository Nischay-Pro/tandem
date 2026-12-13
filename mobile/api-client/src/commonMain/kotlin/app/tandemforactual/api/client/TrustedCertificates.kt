package app.tandemforactual.api.client

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/** A certificate a server presented that this device doesn't trust: its host and SHA-256 fingerprint, to check by eye. */
data class PresentedCertificate(
    val host: String,
    val fingerprint: String,
)

/**
 * Self-signed or private certificates the user chose to trust, each only for its own host and recognised by its
 * SHA-256 fingerprint. Every client in the process uses them, background sync included.
 */
@OptIn(ExperimentalAtomicApi::class)
object TrustedCertificates {
    /** The app preference trusted certificates are kept under, so background work trusts them too. */
    const val PREFERENCE_KEY = "trustedCertificates"

    private class State(
        val byHost: Map<String, Set<String>>,
        val refusalsByHost: Map<String, Int>,
        val lastRefused: PresentedCertificate?,
    )

    private val state = AtomicReference(State(emptyMap(), emptyMap(), null))

    private inline fun update(change: (State) -> State) {
        while (true) {
            val current = state.load()
            if (state.compareAndSet(current, change(current))) return
        }
    }

    private val byHost get() = state.load().byHost

    /** The last certificate refused, so sign-in can offer to trust it. */
    val lastRefused: PresentedCertificate? get() = state.load().lastRefused

    fun trusts(
        host: String,
        fingerprint: String,
    ): Boolean = fingerprint in byHost[host.lowercase()].orEmpty()

    /** Whether the user trusted any certificate for [host], which keeps it on the client that checks them. */
    internal fun hasTrusted(host: String): Boolean = !byHost[host.lowercase()].isNullOrEmpty()

    fun trust(certificate: PresentedCertificate) {
        val host = certificate.host.lowercase()
        update { State(it.byHost + (host to (it.byHost[host].orEmpty() + certificate.fingerprint)), it.refusalsByHost, it.lastRefused) }
    }

    fun forget(host: String) {
        update { State(it.byHost - host.lowercase(), it.refusalsByHost, it.lastRefused) }
    }

    internal fun refused(certificate: PresentedCertificate) {
        val host = certificate.host.lowercase()
        update { State(it.byHost, it.refusalsByHost + (host to (it.refusalsByHost[host] ?: 0) + 1), certificate) }
    }

    /** How many certificate refusals have occurred for [host], used to classify that host's failed request. */
    internal fun refusalsFor(host: String): Int = state.load().refusalsByHost[host.lowercase()] ?: 0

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
        val restored =
            encoded
                .orEmpty()
                .lines()
                .mapNotNull { line ->
                    val (host, fingerprint) = line.split('=', limit = 2).map(String::trim).takeIf { it.size == 2 } ?: return@mapNotNull null
                    (host.lowercase() to fingerprint).takeIf { host.isNotEmpty() && fingerprint.isNotEmpty() }
                }.groupBy({ it.first }, { it.second })
                .mapValues { it.value.toSet() }
        update { State(restored, it.refusalsByHost, it.lastRefused) }
    }
}

/** SHA-256 of a certificate's DER bytes as colon-separated uppercase hex, the way browsers show fingerprints. */
fun certificateFingerprint(der: ByteArray): String =
    sha256(der).joinToString(":") {
        it
            .toUByte()
            .toString(HEX_RADIX)
            .padStart(2, '0')
            .uppercase()
    }

/** The platform's HTTP engine, also accepting a certificate in [TrustedCertificates] for its own host. */
internal expect fun platformHttpClient(block: HttpClientConfig<*>.() -> Unit): HttpClient

private const val HEX_RADIX = 16
