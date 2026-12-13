package app.tandemforactual.ui.core.session

import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val keyringLock = Mutex()

/** Runs [block] alone, so two threads changing the keyring at once can't drop each other's keys. */
private inline fun <T> locked(block: () -> T): T {
    while (!keyringLock.tryLock()) continue
    return try {
        block()
    } finally {
        keyringLock.unlock()
    }
}

/** The keyring's named values, kept in the Keystore or Keychain-backed [store], or in memory without one. */
internal class KeyringEntries(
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

    fun value(name: String): String? = locked { read()[name] }

    fun set(
        name: String,
        value: String?,
    ) {
        locked {
            val values = read()
            write(if (value == null) values - name else values + (name to value))
        }
    }

    /** The value stored under [name], or [created] stored there when there is none yet. */
    fun valueOrPut(
        name: String,
        created: () -> String,
    ): String =
        locked {
            val values = read()
            values[name] ?: created().also { write(values + (name to it)) }
        }

    /** Stores [value] under [name] unless it's already there; true when it wasn't. */
    fun putIfChanged(
        name: String,
        value: String,
    ): Boolean =
        locked {
            val values = read()
            (values[name] != value).also { if (it) write(values + (name to value)) }
        }

    fun remove(names: Set<String>) {
        locked {
            val values = read()
            val remaining = values.filterKeys { it !in names }
            if (remaining.size != values.size) write(remaining)
        }
    }

    fun clear() {
        if (store == null) memory = emptyMap() else store.clear()
    }
}

/** Bumped whenever any keyring in this process writes a budget's entry, so a screen reads it again. */
internal class KeyringWrites {
    private val writes = mutableStateMapOf<String, Int>()

    fun written(budgetId: String) {
        writes[budgetId] = (writes[budgetId] ?: 0) + 1
    }

    fun version(budgetId: String): Int = writes[budgetId] ?: 0

    fun allWritten() = writes.keys.toList().forEach(::written)
}
