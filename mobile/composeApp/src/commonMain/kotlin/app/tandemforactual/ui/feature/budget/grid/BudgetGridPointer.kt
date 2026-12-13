package app.tandemforactual.ui.feature.budget.grid

internal fun BudgetGridState.selected(
    data: BudgetGridData,
    key: GridKey,
): Boolean {
    val range = range(data) ?: return false
    val cell = data.cell(key) ?: return false
    return !range.single && cell in range
}

/** Puts a pointer on [key]: a cell being typed into elsewhere is saved first, then this one opens for typing. */
internal fun BudgetGridState.tap(
    key: GridKey,
    data: BudgetGridData,
    io: BudgetGridIo,
) {
    if (editing && focus != key) finishEditing(data, io)
    focusOn(key)
    startEditing(data, io, null)
}
