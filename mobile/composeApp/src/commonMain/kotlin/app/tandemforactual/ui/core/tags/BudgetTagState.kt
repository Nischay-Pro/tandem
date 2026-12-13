@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.tags

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import app.tandemforactual.data.store.BudgetTag
import app.tandemforactual.data.store.budgetTags
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.ui.core.format.NumberUnits.HEX_RADIX
import app.tandemforactual.ui.core.session.TandemMobileSession

private const val SHORT_HEX_LENGTH = 3
private const val HEX_CHANNEL_LENGTH = 2

private val hexColor = Regex("^#([0-9A-Fa-f]{3}|[0-9A-Fa-f]{6})$")

/** The colour a tag stores as `#RGB` or `#RRGGBB`, or null for the theme's own. */
internal fun tagColor(stored: String?): Color? {
    val hex = stored?.trim()?.takeIf(hexColor::matches)?.drop(1) ?: return null
    val full = if (hex.length == SHORT_HEX_LENGTH) hex.map { "$it$it" }.joinToString("") else hex
    val channels = full.chunked(HEX_CHANNEL_LENGTH).map { it.toInt(HEX_RADIX) }
    return Color(channels[0], channels[1], channels[2])
}

/** The budget's saved tags, kept current as it syncs. */
@Composable
internal fun rememberBudgetTags(
    mobileSession: TandemMobileSession,
    budgetId: String,
): State<List<BudgetTag>> =
    produceState(emptyList(), budgetId, mobileSession.repository) {
        val repository = mobileSession.repository ?: return@produceState
        repository.observeRecords(budgetId, "tag").collect { value = budgetTags(it) }
    }
