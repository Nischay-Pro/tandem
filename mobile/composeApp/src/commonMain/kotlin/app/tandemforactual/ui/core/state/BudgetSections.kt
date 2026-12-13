@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.state
import androidx.compose.runtime.key

internal fun AppState.isBudgetSectionCollapsed(sectionKey: String): Boolean =
    collapsedBudgetSections.split('\u001f').any { it == sectionKey }

internal fun AppState.toggleBudgetSection(sectionKey: String) {
    val collapsed = collapsedBudgetSections.split('\u001f').filter(String::isNotBlank).toMutableSet()
    if (!collapsed.add(sectionKey)) collapsed.remove(sectionKey)
    collapsedBudgetSections = collapsed.joinToString("\u001f")
}

internal fun AppState.collapseBudgetSections(sectionKeys: Iterable<String>) {
    val collapsed = collapsedBudgetSections.split('\u001f').filter(String::isNotBlank).toMutableSet()
    collapsed.addAll(sectionKeys)
    collapsedBudgetSections = collapsed.joinToString("\u001f")
}

internal fun AppState.expandBudgetSections(sectionKeys: Iterable<String>) {
    val toExpand = sectionKeys.toSet()
    val collapsed = collapsedBudgetSections.split('\u001f').filter { it.isNotBlank() && it !in toExpand }
    collapsedBudgetSections = collapsed.joinToString("\u001f")
}

internal fun AppState.isCategoryPinned(categoryId: String): Boolean =
    pinnedCategoryIds.split('\u001f').any { it == categoryPinKey(categoryId) || it == categoryId }

internal fun AppState.togglePinnedCategory(categoryId: String) {
    val pinned = pinnedCategoryIds.split('\u001f').filter(String::isNotBlank).toMutableSet()
    val key = categoryPinKey(categoryId)
    if (key in pinned || categoryId in pinned) {
        pinned.remove(key)
        pinned.remove(categoryId)
    } else {
        pinned.add(key)
    }
    pinnedCategoryIds = pinned.joinToString("\u001f")
}

internal fun AppState.categoryPinKey(categoryId: String): String = "$selectedBudgetId:$categoryId"
