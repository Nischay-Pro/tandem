package app.tandemforactual.android.watch

import app.tandemforactual.android.WATCH_UNLINK_NOTICE_MS
import app.tandemforactual.data.json.long
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.readUnlessLost
import app.tandemforactual.watch.link.LinkCredentials
import app.tandemforactual.watch.link.LinkKeyStore
import java.util.Base64
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * A watch linked to this phone, as Settings lists it; [lastConnectedAtEpochMs] is null until it first connects, and
 * [unlinkedAtEpochMs] is set once the phone unlinked it, until the watch hears it.
 */
internal class LinkedWatch(
    val linkId: String,
    val name: String,
    val createdAtEpochMs: Long,
    val lastConnectedAtEpochMs: Long?,
    val unlinkedAtEpochMs: Long? = null,
)

private class StoredLink(
    val watch: LinkedWatch,
    val key: ByteArray,
)

/**
 * The linked watches and their keys, kept as one value that [secrets] seals with an Android Keystore key. A new link is
 * named by [numberedName] with the lowest number no other linked watch's name uses. A link the phone unlinked keeps its
 * key until its watch has heard, or until [WATCH_UNLINK_NOTICE_MS] passes, after which any use of the store deletes
 * it. Every failure surfaces as IOException or IllegalStateException, the only ones the link contains.
 */
internal class WatchLinkStore(
    private val secrets: DeviceCredentialStore,
    private val clock: () -> Long,
    private val numberedName: (Int) -> String,
    private val io: CoroutineContext = Dispatchers.IO,
) : LinkKeyStore {
    private val lock = Mutex()

    override suspend fun key(linkId: String): ByteArray? = withLinks { links -> links.find { it.watch.linkId == linkId }?.key?.copyOf() }

    override suspend fun unlinking(linkId: String): Boolean =
        withLinks { links -> links.any { it.watch.linkId == linkId && it.watch.unlinkedAtEpochMs != null } }

    /** Records that [linkId]'s watch connected now. */
    suspend fun connected(linkId: String) =
        withLinks { links ->
            if (links.any { it.watch.linkId == linkId }) {
                write(links.map { if (it.watch.linkId == linkId) it.changed(connectedAt = clock()) else it })
            }
        }

    override suspend fun store(credentials: LinkCredentials) =
        withLinks { links ->
            val others = links.filterNot { it.watch.linkId == credentials.linkId }
            val taken = others.filter { it.watch.unlinkedAtEpochMs == null }.map { it.watch.name }.toSet()
            val name = generateSequence(1) { it + 1 }.map(numberedName).first { it !in taken }
            val watch = LinkedWatch(credentials.linkId, name, clock(), lastConnectedAtEpochMs = null)
            write(others + StoredLink(watch, credentials.key.copyOf()))
        }

    override suspend fun discard(linkId: String) {
        remove(linkId)
    }

    /** The linked watches and those yet to hear they were unlinked, oldest first. */
    suspend fun watches(): List<LinkedWatch> = withLinks { links -> links.map { it.watch } }

    /** Unlinks [linkId] on the phone, keeping its key until its watch hears it; returns whether it was linked. */
    suspend fun unlink(linkId: String): Boolean =
        withLinks { links ->
            val linked = links.any { it.watch.linkId == linkId && it.watch.unlinkedAtEpochMs == null }
            if (linked) write(links.map { if (it.watch.linkId == linkId) it.changed(unlinkedAt = clock()) else it })
            linked
        }

    /** Forgets [linkId] and its key, returning whether it was linked. */
    suspend fun remove(linkId: String): Boolean =
        withLinks { links ->
            val kept = links.filterNot { it.watch.linkId == linkId }
            if (kept.size != links.size) write(kept)
            kept.size != links.size
        }

    /** Runs [block] on the links, deleting first those whose watch never heard it was unlinked in time. */
    private suspend fun <T> withLinks(block: (List<StoredLink>) -> T): T =
        withContext(io) {
            lock.withLock {
                phoneFailures {
                    val stored = secrets.readUnlessLost()?.let(::decodeLinks).orEmpty()
                    val links = stored.filterNot { it.expiredAt(clock()) }
                    if (links.size != stored.size) write(links)
                    block(links)
                }
            }
        }

    private fun write(links: List<StoredLink>) {
        if (links.isEmpty()) secrets.clear() else secrets.write(encodeLinks(links))
    }
}

private fun StoredLink.changed(
    connectedAt: Long? = watch.lastConnectedAtEpochMs,
    unlinkedAt: Long? = watch.unlinkedAtEpochMs,
) = StoredLink(LinkedWatch(watch.linkId, watch.name, watch.createdAtEpochMs, connectedAt, unlinkedAt), key)

private fun StoredLink.expiredAt(epochMs: Long) = watch.unlinkedAtEpochMs?.let { epochMs - it >= WATCH_UNLINK_NOTICE_MS } == true

private fun encodeLinks(links: List<StoredLink>): String =
    JsonArray(
        links.map { link ->
            buildJsonObject {
                put(FIELD_ID, link.watch.linkId)
                put(FIELD_KEY, Base64.getEncoder().encodeToString(link.key))
                put(FIELD_NAME, link.watch.name)
                put(FIELD_CREATED, link.watch.createdAtEpochMs)
                link.watch.lastConnectedAtEpochMs?.let { put(FIELD_CONNECTED, it) }
                link.watch.unlinkedAtEpochMs?.let { put(FIELD_UNLINKED, it) }
            }
        },
    ).toString()

private fun decodeLinks(text: String): List<StoredLink> =
    Json.parseToJsonElement(text).jsonArray.map { element ->
        val link = element.jsonObject
        val watch =
            LinkedWatch(
                link.text(FIELD_ID),
                link.text(FIELD_NAME),
                link.text(FIELD_CREATED).toLong(),
                link[FIELD_CONNECTED]?.jsonPrimitive?.long,
                link[FIELD_UNLINKED]?.jsonPrimitive?.long,
            )
        StoredLink(watch, Base64.getDecoder().decode(link.text(FIELD_KEY)))
    }

private fun JsonObject.text(field: String): String = checkNotNull(this[field]) { "A linked watch is missing $field." }.jsonPrimitive.content

private const val FIELD_ID = "id"
private const val FIELD_KEY = "key"
private const val FIELD_NAME = "name"
private const val FIELD_CREATED = "created"
private const val FIELD_CONNECTED = "connected"
private const val FIELD_UNLINKED = "unlinked"
