package app.tandemforactual.data.migration

/** Date-order hint for ambiguous numeric dates such as `03/04/2026` or `03-04-2026`. */
enum class MigrationDateOrder {
    AUTO,
    MONTH_FIRST,
    DAY_FIRST,
}
