package app.tandemforactual.ui.core.ui

import app.tandemforactual.ui.core.state.SelectorGroup
import app.tandemforactual.ui.core.state.SelectorItem

/** What a category picker dialog lists and how it reads. */
internal class CategoryPickerContent(
    val title: String,
    val searchLabel: String,
    val searchPlaceholder: String,
    val noMatches: String,
    val values: List<SelectorItem>,
    val groups: List<SelectorGroup>,
    val balances: SelectorBalances?,
)
