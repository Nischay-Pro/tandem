package app.tandemforactual.ui.core.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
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

internal class KeyringEntries(
    private val store: DeviceCredentialStore?,
) {
    private var memory = emptyMap<String, String>()

    private fun read(): Map<String, String> =
        store?.let { stored ->
            val json = stored.readUnlessLost() ?: return@let emptyMap()
            Json.parseToJsonElement(json).jsonObject.mapValues { it.value.jsonPrimitive.content }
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

internal class KeyringWrites {
    private val writes = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** How many times each budget's entries were written, for screens to collect. */
    val versions: StateFlow<Map<String, Int>> = writes

    fun written(budgetId: String) = writes.update { counts -> counts + (budgetId to (counts[budgetId] ?: 0) + 1) }

    fun allWritten() = writes.update { counts -> counts.mapValues { it.value + 1 } }
}
