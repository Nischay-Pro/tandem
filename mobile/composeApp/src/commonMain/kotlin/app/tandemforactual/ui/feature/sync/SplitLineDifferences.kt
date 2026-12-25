package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.SUBTRANSACTIONS_FIELD
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatSignedCurrency
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.sync_conflict_line_missing
import app.tandemforactual.ui.generated.resources.sync_value_unavailable
import app.tandemforactual.ui.generated.resources.sync_value_uncategorized
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.stringResource

/** The split lines that differ between this device's version and Actual's, as each card shows them. */
internal data class SplitLineDifferences(
    val thisDevice: List<String>,
    val actual: List<String>,
)

private class SplitLine(
    val key: String,
    val categoryId: String?,
    val amount: Long?,
    val notes: String?,
)

private fun JsonObject.splitLines(): List<SplitLine> =
    (this[SUBTRANSACTIONS_FIELD] as? JsonArray)
        .orEmpty()
        .filterIsInstance<JsonObject>()
        .mapIndexed { index, line ->
            val key = line.stringValue(ID_FIELD) ?: "line-$index"
            SplitLine(key, line.stringValue(CATEGORY_FIELD), line.longValue(AMOUNT_FIELD), line.stringValue(NOTES_FIELD))
        }

private fun SplitLine.sameAs(other: SplitLine): Boolean =
    categoryId == other.categoryId && amount == other.amount && notes.orEmpty() == other.notes.orEmpty()

/** The lines of a split that are not the same in both versions, or null when Actual's version isn't loaded or none differ. */
@Composable
internal fun splitLineDifferences(
    thisDevice: JsonObject?,
    actual: JsonObject?,
    names: ConflictFieldNameLookup,
    state: AppState,
): SplitLineDifferences? {
    val mine = thisDevice?.splitLines().orEmpty()
    val theirs = actual?.splitLines().orEmpty()
    val unavailable = stringResource(Res.string.sync_value_unavailable)
    val uncategorized = stringResource(Res.string.sync_value_uncategorized)
    val missing = stringResource(Res.string.sync_conflict_line_missing)
    val privacy = state.conflictPrivacy

    fun SplitLine.category() = privacy.name(categoryId?.let { names.categories[it] ?: unavailable } ?: uncategorized)

    @Composable
    fun pair(
        first: String,
        second: String,
    ) = stringResource(Res.string.session_dot_pair, first, second)

    @Composable
    fun SplitLine.shown(): String {
        val amountText = amount?.let { privacy.amount(state.formatSignedCurrency(it)) } ?: unavailable
        val withAmount = pair(category(), amountText)
        return notes?.takeIf(String::isNotBlank)?.let { pair(withAmount, privacy.note(it)) } ?: withAmount
    }
    val differing =
        (mine.map { it.key } + theirs.map { it.key }).distinct().filter { key ->
            val a = mine.firstOrNull { it.key == key }
            val b = theirs.firstOrNull { it.key == key }
            a == null || b == null || !a.sameAs(b)
        }
    if (actual == null || differing.isEmpty()) return null

    @Composable
    fun side(
        own: List<SplitLine>,
        other: List<SplitLine>,
    ) = differing.mapNotNull { key ->
        own.firstOrNull { it.key == key }?.shown()
            ?: other.firstOrNull { it.key == key }?.let { pair(it.category(), missing) }
    }
    return SplitLineDifferences(side(mine, theirs), side(theirs, mine))
}
