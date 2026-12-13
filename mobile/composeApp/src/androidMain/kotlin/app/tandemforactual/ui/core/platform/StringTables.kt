@file:OptIn(ExperimentalResourceApi::class, InternalResourceApi::class)

package app.tandemforactual.ui.core.platform

import android.content.Context
import androidx.compose.runtime.ProvidedValue
import app.tandemforactual.ui.core.VALUES_FIELD
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.InternalResourceApi
import org.jetbrains.compose.resources.LocalResourceReader
import org.jetbrains.compose.resources.ResourceReader
import org.jetbrains.compose.resources.getResourceUri
import org.jetbrains.compose.resources.readResourceBytes

/**
 * Serves each Compose string table from memory once read, so a string shown for the first time is sliced from memory
 * instead of reopening the asset while the main thread waits. [preload] reads the start-up language's tables early.
 */
internal object StringTables : ResourceReader {
    private const val DIRECTORY = "composeResources/app.tandemforactual.ui.generated.resources"
    private const val TABLE = "strings.commonMain.cvr"
    private val tables = ConcurrentHashMap<String, ByteArray>()

    /** Reads the tables the device language resolves to, falling back to the default one; call it off the main thread. */
    fun preload(context: Context) {
        val folders =
            context.assets
                .list(DIRECTORY)
                ?.toSet()
                .orEmpty()
        tableFolders(Locale.getDefault())
            .filter { it in folders }
            .forEach { folder ->
                val path = "$DIRECTORY/$folder/$TABLE"
                runCatching { context.assets.open(path).use { it.readBytes() } }.onSuccess { tables.putIfAbsent(path, it) }
            }
    }

    override suspend fun read(path: String): ByteArray = readResourceBytes(path)

    override suspend fun readPart(
        path: String,
        offset: Long,
        size: Long,
    ): ByteArray {
        val table = tables[path] ?: readResourceBytes(path).also { if (path.endsWith(".cvr")) tables.putIfAbsent(path, it) }
        return table.copyOfRange(offset.toInt(), (offset + size).toInt())
    }

    override fun getUri(path: String): String = getResourceUri(path)
}

/** Resource folders a locale's strings come from, most specific first. */
internal fun tableFolders(locale: Locale): List<String> =
    listOfNotNull(
        locale.country.takeIf { it.isNotEmpty() }?.let { "values-${locale.language}-r$it" },
        "values-${locale.language}",
        VALUES_FIELD,
    )

/** Reads the start-up language's string tables; call it off the main thread, before the first frame. */
fun preloadStringTables(context: Context) = StringTables.preload(context)

/** Makes the strings of a composition load through [StringTables]. */
fun stringTablesProvided(): ProvidedValue<*> = LocalResourceReader provides StringTables
