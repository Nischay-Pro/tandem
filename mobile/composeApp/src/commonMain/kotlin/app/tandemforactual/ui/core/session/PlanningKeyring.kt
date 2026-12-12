package app.tandemforactual.ui.core.session

import androidx.compose.runtime.mutableStateMapOf
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningKeys
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val keyringLock = Mutex()

private const val PENDING = "pending:"
private const val REFUSED = "refused:"

/** Where starting planning sync over stands for a budget. */
internal sealed interface StartOverMark {
    /** Waiting to learn whether the server took the key [keyId]. */
    class Pending(
        val keyId: String,
    ) : StartOverMark

    /** Another device already started over with the key [keyId]; null until this device learns which key that is. */
    class Refused(
        val keyId: String?,
    ) : StartOverMark
}

/** Runs [block] alone, so two threads changing the keyring at once can't drop each other's keys. */
private inline fun <T> locked(block: () -> T): T {
    while (!keyringLock.tryLock()) continue
    return try {
        block()
    } finally {
        keyringLock.unlock()
    }
}

/** Bumped whenever any keyring in this process writes a budget's start-over mark, so a screen reads it again. */
private val startOverMarkWrites = mutableStateMapOf<String, Int>()

private fun startOverMarkWritten(budgetId: String) {
    startOverMarkWrites[budgetId] = (startOverMarkWrites[budgetId] ?: 0) + 1
}

/** Bumped whenever any keyring in this process writes a budget's recovery key or marks it saved, so a screen reads it again. */
private val recoveryKeyWrites = mutableStateMapOf<String, Int>()

private fun recoveryKeyWritten(budgetId: String) {
    recoveryKeyWrites[budgetId] = (recoveryKeyWrites[budgetId] ?: 0) + 1
}

/**
 * Each budget's random planning key, kept in the Keystore or Keychain-backed [store]. Without a store, keys last only as
 * long as the process, which is what tests want.
 */
@OptIn(ExperimentalEncodingApi::class)
internal class PlanningKeyring(
    private val store: DeviceCredentialStore?,
) {
    private var memory = emptyMap<String, String>()

    private fun read(): Map<String, String> =
        store?.let { stored ->
            stored.read()?.let { json -> Json.parseToJsonElement(json).jsonObject.mapValues { it.value.jsonPrimitive.content } }.orEmpty()
        } ?: memory

    private fun write(keys: Map<String, String>) {
        if (store == null) memory = keys else store.write(JsonObject(keys.mapValues { JsonPrimitive(it.value) }).toString())
    }

    private fun value(name: String): String? = locked { read()[name] }

    private fun set(
        name: String,
        value: String?,
    ) {
        locked {
            val values = read()
            write(if (value == null) values - name else values + (name to value))
        }
    }

    /** The value stored under [name], or [created] stored there when there is none yet. */
    private fun valueOrPut(
        name: String,
        created: () -> String,
    ): String =
        locked {
            val values = read()
            values[name] ?: created().also { write(values + (name to it)) }
        }

    /** The budget's planning key, created the first time it's needed. */
    fun key(budgetId: String): ByteArray = Base64.decode(valueOrPut(budgetId) { Base64.encode(PlanningCipher.newKey()) })

    fun cipherFor(budgetId: String): PlanningCipher = PlanningCipher(key(budgetId))

    /** The budget's planning key when this device has one, without creating one. */
    fun existingKey(budgetId: String): ByteArray? = value(budgetId)?.let(Base64::decode)

    /** Adopts the key another device shared, after the local records have been re-sealed with it. */
    fun replaceKey(
        budgetId: String,
        key: ByteArray,
    ) = set(budgetId, Base64.encode(key))

    /** The secret that wraps the planning key for a budget without Actual encryption; share it to add a device. */
    fun recoveryKey(budgetId: String): ByteArray =
        Base64.decode(valueOrPut("recovery:$budgetId") { Base64.encode(PlanningCipher.newKey()) })

    fun setRecoveryKey(
        budgetId: String,
        key: ByteArray,
    ) {
        set("recovery:$budgetId", Base64.encode(key))
        recoveryKeyWritten(budgetId)
    }

    /** Changes whenever any keyring in this process writes [budgetId]'s recovery key or marks it saved. */
    fun recoveryKeyVersion(budgetId: String): Int = recoveryKeyWrites[budgetId] ?: 0

    /** The recovery key in use before a key replacement, kept until the replacement reaches the server. */
    fun previousRecoveryKey(budgetId: String): ByteArray? = value("previous-recovery:$budgetId")?.let(Base64::decode)

    fun setPreviousRecoveryKey(
        budgetId: String,
        key: ByteArray?,
    ) = set("previous-recovery:$budgetId", key?.let(Base64::encode))

    /** Where starting planning sync over stands for a budget; null when nothing is pending or refused. */
    fun startOverMark(budgetId: String): StartOverMark? =
        value("start-over:$budgetId")?.let {
            val keyId = it.substringAfter(':')
            if (it.startsWith(PENDING)) StartOverMark.Pending(keyId) else StartOverMark.Refused(keyId.ifEmpty { null })
        }

    fun setStartOverMark(
        budgetId: String,
        mark: StartOverMark?,
    ) {
        set(
            "start-over:$budgetId",
            when (mark) {
                is StartOverMark.Pending -> PENDING + mark.keyId
                is StartOverMark.Refused -> REFUSED + mark.keyId.orEmpty()
                null -> null
            },
        )
        startOverMarkWritten(budgetId)
    }

    /** Changes whenever any keyring in this process writes [budgetId]'s start-over mark; reading it lets a screen follow the mark. */
    fun startOverMarkVersion(budgetId: String): Int = startOverMarkWrites[budgetId] ?: 0

    /** The id of the planning key a start over asked the server for, until this device learns whether it took it. */
    fun pendingStartOver(budgetId: String): String? = (startOverMark(budgetId) as? StartOverMark.Pending)?.keyId

    /** Whether the person said they saved the budget's current recovery key; a new key needs saving again. */
    fun recoveryKeySaved(budgetId: String): Boolean = value("recovery-saved:$budgetId") == PlanningKeys.keyId(recoveryKey(budgetId))

    fun markRecoveryKeySaved(budgetId: String) {
        set("recovery-saved:$budgetId", PlanningKeys.keyId(recoveryKey(budgetId)))
        recoveryKeyWritten(budgetId)
    }

    /** Takes the one chance to ask to save the budget's current recovery key: true the first time for each key, never after. */
    fun takeRecoveryKeyPrompt(budgetId: String): Boolean {
        val keyId = PlanningKeys.keyId(recoveryKey(budgetId))
        return locked {
            val values = read()
            val name = "recovery-prompted:$budgetId"
            (values[name] != keyId).also { if (it) write(values + (name to keyId)) }
        }
    }

    fun forget(budgetId: String) {
        locked {
            val values = read()
            val remaining =
                values.filterKeys {
                    it != budgetId &&
                        it != "recovery:$budgetId" &&
                        it != "previous-recovery:$budgetId" &&
                        it != "recovery-saved:$budgetId" &&
                        it != "recovery-prompted:$budgetId" &&
                        it != "start-over:$budgetId"
                }
            if (remaining.size != values.size) write(remaining)
            startOverMarkWritten(budgetId)
            recoveryKeyWritten(budgetId)
        }
    }

    fun forgetAll() {
        if (store == null) memory = emptyMap() else store.clear()
        startOverMarkWrites.keys.toList().forEach(::startOverMarkWritten)
        recoveryKeyWrites.keys.toList().forEach(::recoveryKeyWritten)
    }
}

/** Shows a recovery key as eight groups of eight hex digits, easy to read aloud or type. */
internal fun formatRecoveryKey(key: ByteArray): String =
    key.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }.chunked(8).joinToString(" ")

internal fun parseRecoveryKey(text: String): ByteArray? {
    val hex = text.filter { !it.isWhitespace() && it != '-' }.lowercase()
    if (hex.length != 64 || hex.any { it !in "0123456789abcdef" }) return null
    return hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
