package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.header_sort_balance_ascending
import app.tandemforactual.ui.generated.resources.header_sort_balance_descending
import app.tandemforactual.ui.generated.resources.header_sort_name_ascending
import app.tandemforactual.ui.generated.resources.header_sort_name_descending
import org.jetbrains.compose.resources.StringResource

/** A one-time sort of the budget's accounts within each group; [ascending] picks the up or down arrow. */
internal enum class AccountSort(
    val label: StringResource,
    val ascending: Boolean,
) {
    NAME_ASCENDING(Res.string.header_sort_name_ascending, true),
    NAME_DESCENDING(Res.string.header_sort_name_descending, false),
    BALANCE_ASCENDING(Res.string.header_sort_balance_ascending, true),
    BALANCE_DESCENDING(Res.string.header_sort_balance_descending, false),
}
