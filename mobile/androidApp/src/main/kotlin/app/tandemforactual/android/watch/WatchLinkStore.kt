package app.tandemforactual.android.watch

import app.tandemforactual.android.WATCH_UNLINK_NOTICE_MS
import app.tandemforactual.ui.core.session.DeviceCredentialStore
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
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put

/** A watch linked to this phone, as Settings lists it; [lastConnectedAtEpochMs] is null until it first connects. */
internal class LinkedWatch(
    val linkId: String,
    val name: String,
    val createdAtEpochMs: Long,
    val lastConnectedAtEpochMs: Long?,
)

/** How many watches are linked, and how many the phone unlinked that have yet to hear it. */
internal class LinkCounts(
    val linked: Int,
    val unlinking: Int,
)

/** A link and its key; [unlinkedAtEpochMs] is set once the phone unlinked it, until its watch hears it. */
private class StoredLink(
    val watch: LinkedWatch,
    val key: ByteArray,
    val unlinkedAtEpochMs: Long? = null,
)

/**
 * The linked watches and their keys, kept as one value that [secrets] seals with an Android Keystore key. A new link is
 * named by [numberedName] with the lowest number no other watch's name uses. A link the phone unlinked keeps its key,
 * unlisted, until its watch has heard or [WATCH_UNLINK_NOTICE_MS] passes. Every failure surfaces as IOException or
 * IllegalStateException, the only ones the link contains.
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
        withLinks { links -> links.any { it.watch.linkId == linkId && it.unlinkedAtEpochMs != null } }

    /** Records that [linkId]'s watch connected now. */
    suspend fun connected(linkId: String) =
        withLinks { links ->
            if (links.any { it.watch.linkId == linkId }) {
                write(links.map { if (it.watch.linkId == linkId) it.connectedAt(clock()) else it })
            }
        }

    override suspend fun store(credentials: LinkCredentials) =
        withLinks { links ->
            val others = links.filterNot { it.watch.linkId == credentials.linkId }
            val taken = others.filter { it.unlinkedAtEpochMs == null }.map { it.watch.name }.toSet()
            val name = generateSequence(1) { it + 1 }.map(numberedName).first { it !in taken }
            val watch = LinkedWatch(credentials.linkId, name, clock(), lastConnectedAtEpochMs = null)
            write(others + StoredLink(watch, credentials.key.copyOf()))
        }

    /** The linked watches, oldest first. */
    suspend fun watches(): List<LinkedWatch> = withLinks { links -> links.filter { it.unlinkedAtEpochMs == null }.map { it.watch } }

    /** The counts of linked and unlinking watches, deleting the keys of watches that never heard in time. */
    suspend fun counts(): LinkCounts =
        withStored { stored ->
            val links = stored.current()
            if (links.size != stored.size) write(links)
            LinkCounts(links.count { it.unlinkedAtEpochMs == null }, links.count { it.unlinkedAtEpochMs != null })
        }

    /** Unlinks [linkId] on the phone, keeping its key until its watch hears it; returns whether it was linked. */
    suspend fun unlink(linkId: String): Boolean =
        withLinks { links ->
            val linked = links.any { it.watch.linkId == linkId && it.unlinkedAtEpochMs == null }
            if (linked) write(links.map { if (it.watch.linkId == linkId) StoredLink(it.watch, it.key, clock()) else it })
            linked
        }

    /** Forgets [linkId] and its key, returning whether it was linked. */
    suspend fun remove(linkId: String): Boolean =
        withLinks { links ->
            val kept = links.filterNot { it.watch.linkId == linkId }
            if (kept.size != links.size) write(kept)
            kept.size != links.size
        }

    private suspend fun <T> withLinks(block: (List<StoredLink>) -> T): T = withStored { block(it.current()) }

    private suspend fun <T> withStored(block: (List<StoredLink>) -> T): T =
        withContext(io) {
            lock.withLock { phoneFailures { block(secrets.read()?.let(::decodeLinks).orEmpty()) } }
        }

    /** These links without the unlinked ones whose watch never heard in time. */
    private fun List<StoredLink>.current(): List<StoredLink> = filterNot { it.expiredAt(clock()) }

    private fun write(links: List<StoredLink>) {
        if (links.isEmpty()) secrets.clear() else secrets.write(encodeLinks(links))
    }
}

private fun StoredLink.connectedAt(epochMs: Long) =
    StoredLink(LinkedWatch(watch.linkId, watch.name, watch.createdAtEpochMs, epochMs), key, unlinkedAtEpochMs)

private fun StoredLink.expiredAt(epochMs: Long) = unlinkedAtEpochMs?.let { epochMs - it >= WATCH_UNLINK_NOTICE_MS } == true

private fun encodeLinks(links: List<StoredLink>): String =
    JsonArray(
        links.map { link ->
            buildJsonObject {
                put(FIELD_ID, link.watch.linkId)
                put(FIELD_KEY, Base64.getEncoder().encodeToString(link.key))
                put(FIELD_NAME, link.watch.name)
                put(FIELD_CREATED, link.watch.createdAtEpochMs)
                link.watch.lastConnectedAtEpochMs?.let { put(FIELD_CONNECTED, it) }
                link.unlinkedAtEpochMs?.let { put(FIELD_UNLINKED, it) }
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
            )
        StoredLink(watch, Base64.getDecoder().decode(link.text(FIELD_KEY)), link[FIELD_UNLINKED]?.jsonPrimitive?.long)
    }

private fun JsonObject.text(field: String): String = checkNotNull(this[field]) { "A linked watch is missing $field." }.jsonPrimitive.content

private const val FIELD_ID = "id"
private const val FIELD_KEY = "key"
private const val FIELD_NAME = "name"
private const val FIELD_CREATED = "created"
private const val FIELD_CONNECTED = "connected"
private const val FIELD_UNLINKED = "unlinked"
