package app.tandemforactual.ui.core.format

internal data class DecimalSeparators(
    val decimal: Char,
    val grouping: Char,
    val primaryGroupingSize: Int = 3,
    val secondaryGroupingSize: Int = primaryGroupingSize,
)
