package app.tandemforactual.data.database

data class AccountDayAggregate(
    val accountId: String,
    val date: String,
    val amountMinor: Long,
)
