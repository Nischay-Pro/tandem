@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.tags

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import app.tandemforactual.data.store.BudgetTag
import app.tandemforactual.data.store.budgetTags
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.ui.core.session.TandemMobileSession

private val hexColor = Regex("^#([0-9A-Fa-f]{3}|[0-9A-Fa-f]{6})$")

/** The colour a tag stores as `#RGB` or `#RRGGBB`, or null for the theme's own. */
internal fun tagColor(stored: String?): Color? {
    val hex = stored?.trim()?.takeIf(hexColor::matches)?.drop(1) ?: return null
    val full = if (hex.length == 3) hex.map { "$it$it" }.joinToString("") else hex
    return Color(full.substring(0, 2).toInt(16), full.substring(2, 4).toInt(16), full.substring(4, 6).toInt(16))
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
