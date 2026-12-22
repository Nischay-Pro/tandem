package app.tandemforactual.api.client

import app.tandemforactual.data.json.intOrNull
import app.tandemforactual.data.json.longOrNull
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The most valued coins, kept for a week in memory and, when [path] is set, in that file, so the coin picker rarely asks
 * for them. Pages are fetched one at a time with [pause] between them.
 */
class CoinCatalog(
    private val path: String?,
    private val now: () -> Long,
    private val pause: suspend () -> Unit,
) {
    private var memory: Pair<Long, List<CryptoCoin>>? = null

    /** The kept list without asking anyone; empty when there is none. */
    fun saved(): List<CryptoCoin> = load()?.second.orEmpty()

    /** The kept list, fetched again first when it is missing or a week old. */
    suspend fun fresh(source: CryptoPriceSource): List<CryptoCoin> {
        load()?.takeIf { now() - it.first < MAX_AGE_MILLIS }?.let { return it.second }
        val coins = mutableListOf<CryptoCoin>()
        var start: Int? = 0
        while (start != null && coins.size < SIZE) {
            if (coins.isNotEmpty()) pause()
            val page = source.coins(start)
            coins += page.coins
            start = page.nextStart.takeIf { page.coins.isNotEmpty() }
        }
        val kept = now() to coins.distinctBy { it.id }.take(SIZE)
        memory = kept
        path?.let { runCatching { write(it, kept) } }
        return kept.second
    }

    private fun load(): Pair<Long, List<CryptoCoin>>? = memory ?: path?.let(::read)?.also { memory = it }

    private fun read(file: String): Pair<Long, List<CryptoCoin>>? =
        runCatching {
            val body = Json.parseToJsonElement(SystemFileSystem.source(Path(file)).buffered().use { it.readString() }) as JsonObject
            val savedAt = checkNotNull((body.getValue("savedAt") as JsonPrimitive).longOrNull)
            val coins =
                (body.getValue("coins") as JsonArray).map { element ->
                    val coin = element as JsonObject
                    CryptoCoin(
                        coin.getValue("id").text(),
                        coin.getValue("symbol").text(),
                        coin.getValue("name").text(),
                        (coin["rank"] as? JsonPrimitive)?.intOrNull,
                    )
                }
            savedAt to coins
        }.getOrNull()

    private fun write(
        file: String,
        kept: Pair<Long, List<CryptoCoin>>,
    ) {
        val coins =
            kept.second.map { coin ->
                JsonObject(
                    mapOf(
                        "id" to JsonPrimitive(coin.id),
                        "symbol" to JsonPrimitive(coin.symbol),
                        "name" to JsonPrimitive(coin.name),
                        "rank" to JsonPrimitive(coin.rank),
                    ),
                )
            }
        val body = JsonObject(mapOf("savedAt" to JsonPrimitive(kept.first), "coins" to JsonArray(coins)))
        val target = Path(file)
        target.parent?.let { SystemFileSystem.createDirectories(it) }
        val partial = Path("$file.partial")
        SystemFileSystem.sink(partial).buffered().use { it.writeString(body.toString()) }
        SystemFileSystem.atomicMove(partial, target)
    }

    private fun JsonElement.text(): String = (this as JsonPrimitive).content

    private companion object {
        const val SIZE = 300
        const val MAX_AGE_MILLIS = 7 * 24 * 60 * 60 * 1000L
    }
}
