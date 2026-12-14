package app.tandemforactual.data.actual

/** The stretch of this device's change log a [deleteCategory] wrote, after [after] up to [through], for [restoreCategory]. */
data class CategoryDeletion(
    val categoryId: String,
    val after: String,
    val through: String,
)
