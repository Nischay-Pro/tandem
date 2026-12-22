@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.PICKER_SEARCH_THRESHOLD
import app.tandemforactual.ui.core.session.recentPayeeIds
import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem

/** The payees used most recently, in that order, above the rest under [othersTitle], as Actual groups them. */
internal fun recentPayeeGroup(
    values: List<SelectorItem>,
    recentPayeeIds: List<String>,
    title: String,
    othersTitle: String,
): List<SelectorGroup> {
    val byId = values.associateBy { it.id }
    val recent = recentPayeeIds.mapNotNull { byId[it] }
    return if (recent.isEmpty() ||
        values.size <= PICKER_SEARCH_THRESHOLD
    ) {
        emptyList()
    } else {
        val others = values.filter { it.id.isNotEmpty() && it !in recent }
        listOf(SelectorGroup(title, recent, pinned = true), SelectorGroup(othersTitle, others))
    }
}
