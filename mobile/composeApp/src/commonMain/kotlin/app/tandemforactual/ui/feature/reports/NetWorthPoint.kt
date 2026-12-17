package app.tandemforactual.ui.feature.reports

internal data class NetWorthPoint(
    val monthId: String,
    val month: String,
    val allAccountsAssetsMinor: Long,
    val allAccountsDebtsMinor: Long,
    val missingRates: Set<String> = emptySet(),
) {
    val allAccountsMinor: Long get() = allAccountsAssetsMinor - allAccountsDebtsMinor
}
