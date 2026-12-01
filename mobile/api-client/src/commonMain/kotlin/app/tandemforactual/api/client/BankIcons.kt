package app.tandemforactual.api.client

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Where downloaded bank icons, and domains that had none, are kept between launches. */
interface BankIconStore {
    suspend fun icon(host: String): BankIcon?

    /** When [host]'s icon was last downloaded or confirmed, or null when that isn't known. */
    suspend fun savedAt(host: String): Long?

    suspend fun saveIcon(
        host: String,
        icon: BankIcon,
        at: Long,
    )

    suspend fun missingSince(host: String): Long?

    suspend fun saveMissing(
        host: String,
        at: Long,
    )

    suspend fun clear()
}

/**
 * Bank icons by domain, kept for offline use and fetched again once a week so a bank's new logo shows up. The saved icon
 * is served until a fresh one arrives, and kept when the site has none or can't be reached. A domain without an icon
 * isn't asked again for a week (six hours when the site couldn't be reached), so a broken site never causes a stream
 * of retries.
 */
class BankIcons(
    private val store: BankIconStore,
    private val fetcher: BankIconFetcher,
    private val now: () -> Long,
) {
    private val lock = Mutex()

    /** The cached icon for [domain], without touching the network. */
    suspend fun cached(domain: String): BankIcon? = bankIconHost(domain)?.let { store.icon(it) }

    /**
     * The icon for [domain]: the saved one while it's under a week old, otherwise a fresh download, falling back to the
     * saved one when that fails. Without a saved icon, a recent miss isn't asked again.
     */
    suspend fun icon(domain: String): BankIcon? {
        val host = bankIconHost(domain) ?: return null
        return lock.withLock {
            val saved = store.icon(host)
            if (saved != null) {
                val at = store.savedAt(host)
                if (at != null && now() - at < REFRESH_AFTER_MILLIS) return@withLock saved
            } else {
                val missing = store.missingSince(host)
                if (missing != null && now() - missing < RETRY_AFTER_MILLIS) return@withLock null
            }
            val icon =
                try {
                    fetcher.fetch(host)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    val retryAt = now() - RETRY_AFTER_MILLIS + UNREACHABLE_RETRY_MILLIS
                    if (saved != null) store.saveIcon(host, saved, retryAt) else store.saveMissing(host, retryAt)
                    return@withLock saved
                }
            when {
                icon != null -> store.saveIcon(host, icon, now())
                saved != null -> store.saveIcon(host, saved, now())
                else -> store.saveMissing(host, now())
            }
            icon ?: saved
        }
    }

    /** Deletes every downloaded icon and every remembered miss. */
    suspend fun clear() = lock.withLock { store.clear() }

    companion object {
        const val RETRY_AFTER_MILLIS = 7L * 24 * 60 * 60 * 1000
        const val REFRESH_AFTER_MILLIS = RETRY_AFTER_MILLIS
        const val UNREACHABLE_RETRY_MILLIS = 6L * 60 * 60 * 1000
    }
}
