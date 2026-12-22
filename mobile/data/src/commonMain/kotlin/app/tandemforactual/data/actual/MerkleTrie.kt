package app.tandemforactual.data.actual

import app.tandemforactual.data.json.intOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Actual's trinary radix trie of message timestamps, keyed by minutes in base 3. Each node's hash is the XOR of the
 * hashes beneath it, kept as a signed 32-bit integer like JavaScript's `^` operator.
 */
data class MerkleTrie(
    val hash: Int = 0,
    val children: Map<Char, MerkleTrie> = emptyMap(),
) {
    fun insert(timestamp: ActualTimestamp): MerkleTrie = insertAll(listOf(timestamp))

    fun insertAll(timestamps: Iterable<ActualTimestamp>): MerkleTrie {
        val root = TrieBuilder(this)
        for (timestamp in timestamps) {
            val hash = timestamp.hash().toInt()
            var node = root
            node.hash = node.hash xor hash
            for (c in (timestamp.millis / MILLIS_PER_MINUTE).toString(KEY_RADIX)) {
                node = node.child(c)
                node.hash = node.hash xor hash
            }
        }
        return root.build()
    }

    /** Keeps the newest [n] branches at every level, as Actual does before storing or sending a trie. */
    fun prune(n: Int = 2): MerkleTrie {
        if (hash == 0) return this
        val kept = children.keys.sorted().takeLast(n)
        return MerkleTrie(hash, kept.associateWith { children.getValue(it).prune(n) })
    }

    fun toJson(): JsonObject =
        buildJsonObject {
            children.keys.sorted().forEach { put(it.toString(), children.getValue(it).toJson()) }
            put("hash", JsonPrimitive(hash))
        }

    companion object {
        fun fromJson(json: String): MerkleTrie = fromJson(Json.parseToJsonElement(json).jsonObject)

        fun fromJson(json: JsonObject): MerkleTrie =
            MerkleTrie(
                hash = (json["hash"] as? JsonPrimitive)?.intOrNull ?: 0,
                children =
                    json
                        .filterKeys { it in TRIE_KEYS }
                        .mapKeys { it.key[0] }
                        .mapValues { (_, value: JsonElement) -> fromJson(value.jsonObject) },
            )

        /** The earliest time at which two tries may differ, or null when they match. */
        fun diff(
            first: MerkleTrie,
            second: MerkleTrie,
        ): Long? {
            if (first.hash == second.hash) return null
            var node1 = first
            var node2 = second
            var key = ""
            var diffKey = firstDifference(node1, node2)
            while (diffKey != null) {
                key += diffKey
                node1 = node1.children.getValue(diffKey)
                node2 = node2.children.getValue(diffKey)
                diffKey = firstDifference(node1, node2)
            }
            return keyToTimestamp(key)
        }

        /** The first branch both tries have whose hashes differ, looking no further than a branch only one of them has. */
        private fun firstDifference(
            first: MerkleTrie,
            second: MerkleTrie,
        ): Char? =
            (first.children.keys + second.children.keys)
                .sorted()
                .takeWhile { it in first.children && it in second.children }
                .firstOrNull { first.children.getValue(it).hash != second.children.getValue(it).hash }

        fun keyToTimestamp(key: String): Long = key.padEnd(KEY_LENGTH, '0').toLong(KEY_RADIX) * MILLIS_PER_MINUTE

        private val TRIE_KEYS = setOf("0", "1", "2")
        private const val KEY_RADIX = 3
        private const val KEY_LENGTH = 16
        private const val MILLIS_PER_MINUTE = 60_000L
    }
}

private class TrieBuilder(
    private val base: MerkleTrie,
) {
    var hash = base.hash
    private val edited = HashMap<Char, TrieBuilder>()

    fun child(key: Char): TrieBuilder = edited.getOrPut(key) { TrieBuilder(base.children[key] ?: MerkleTrie()) }

    fun build(): MerkleTrie = MerkleTrie(hash, base.children + edited.mapValues { it.value.build() })
}
