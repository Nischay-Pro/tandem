package app.tandemforactual.data.formula

/** The kinds of error a formula cell can hold, named as Actual shows them after "Formula error:". */
enum class FormulaErrorType {
    DIV_BY_ZERO,
    NAME,
    VALUE,
    NUM,
    NA,
    ERROR,
}

/** A value inside a formula, as Actual's spreadsheet engine holds it. */
sealed interface FormulaValue {
    data class Number(
        val value: Double,
    ) : FormulaValue

    data class Text(
        val value: String,
    ) : FormulaValue

    data class Bool(
        val value: Boolean,
    ) : FormulaValue

    data class Error(
        val type: FormulaErrorType,
    ) : FormulaValue

    /** A column of values, such as the categories a query covers. */
    data class Range(
        val values: List<FormulaValue>,
    ) : FormulaValue

    /** The two or more texts REGEXEXTRACT found, which only CONCATENATE is known to read as Actual does. */
    data class Matches(
        val values: List<String>,
    ) : FormulaValue

    data object Empty : FormulaValue
}

/** A function Actual knows that Tandem can't calculate yet; the card says so instead of showing a wrong value. */
class UnsupportedFormulaException(
    val function: String,
) : IllegalStateException("Tandem can't calculate $function yet")

/** A saved filter Tandem can't apply, such as a field or operator a newer Actual added, so its figures aren't known. */
class UnsupportedFilterException : IllegalStateException("Tandem can't apply this filter yet")
