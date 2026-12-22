package app.tandemforactual.ui.app

import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.ui.core.MENU_PINS_UNSET
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_add_transaction
import app.tandemforactual.ui.generated.resources.menu_bill_calendar
import app.tandemforactual.ui.generated.resources.menu_budget_checkup
import app.tandemforactual.ui.generated.resources.menu_retirement_savings
import app.tandemforactual.ui.generated.resources.menu_scan_a_receipt
import app.tandemforactual.ui.generated.resources.menu_spending_trends

internal val defaultMenuPins =
    listOf(
        Res.string.menu_add_transaction,
        Res.string.menu_scan_a_receipt,
        Res.string.menu_bill_calendar,
        Res.string.menu_spending_trends,
        Res.string.menu_retirement_savings,
        Res.string.menu_budget_checkup,
    ).map { it.key }

internal fun decodeMenuPins(raw: String): List<String> =
    if (raw == MENU_PINS_UNSET) defaultMenuPins else raw.split('\n').filter { it.isNotBlank() }

internal fun toggleMenuPin(
    raw: String,
    id: String,
): String {
    val pins = decodeMenuPins(raw)
    return (if (id in pins) pins - id else pins + id).joinToString("\n")
}

/** Pinned features first, plus anything that needs attention; everything else waits behind "All features". */
internal class MenuSections(
    val pinned: List<AppMenuItem>,
    val others: List<AppMenuItem>,
)

internal fun menuSections(
    items: List<AppMenuItem>,
    raw: String,
): MenuSections {
    val pins = decodeMenuPins(raw)
    val alerts = items.filter { it.hintIsAlert && it.id !in pins }
    val pinned = items.filter { it.id in pins }.sortedBy { pins.indexOf(it.id) }
    return MenuSections(alerts + pinned, items.filterNot { it.id in pins || it.hintIsAlert || it.searchWords != null })
}

internal fun searchMenu(
    items: List<AppMenuItem>,
    query: String,
    text: (AppMenuItem) -> String,
): List<AppMenuItem> {
    val words = normalize(query).split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return items.filter { item ->
        val searchable = normalize(text(item))
        words.all { it in searchable }
    }
}

private fun normalize(text: String): String =
    normalisedText(text)
        .replace('’', '\'')
        .replace(Regex("\\s+"), " ")
        .trim()
