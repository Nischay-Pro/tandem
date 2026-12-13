@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.session.recentPayeeIds
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem

private const val MAX_PAYEES_WITHOUT_RECENT_GROUP = 8

/** The payees used most recently, in that order, shown above the full list. */
internal fun recentPayeeGroup(
    values: List<SelectorItem>,
    recentPayeeIds: List<String>,
    title: String,
): List<SelectorGroup> {
    val byId = values.associateBy { it.id }
    val recent = recentPayeeIds.mapNotNull { byId[it] }
    return if (recent.isEmpty() ||
        values.size <= MAX_PAYEES_WITHOUT_RECENT_GROUP
    ) {
        emptyList()
    } else {
        listOf(SelectorGroup(title, recent, pinned = true))
    }
}
