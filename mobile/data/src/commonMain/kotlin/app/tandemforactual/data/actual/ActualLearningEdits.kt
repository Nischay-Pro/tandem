package app.tandemforactual.data.actual

fun ActualBudgetEdits.setLearnCategories(on: Boolean) = writer.batch { CategoryLearningSwitches(writer).setEnabled(on) }

fun ActualBudgetEdits.setPayeeLearnsCategories(
    id: String,
    on: Boolean,
) = writer.batch {
    regularPayee(id) ?: fail("Choose a payee in this budget")
    CategoryLearningSwitches(writer).setPayeeLearns(id, on)
}
