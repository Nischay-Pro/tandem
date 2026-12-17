package app.tandemforactual.data.store

/** The words widgets outside the app show, in the device language. */
class WidgetSnapshotText(
    val budget: String,
    val savedThisMonth: String,
    val spentThisMonth: String,
    val moreThanLastMonth: suspend (String) -> String,
    val lessThanLastMonth: suspend (String) -> String,
    val over: suspend (String) -> String,
    val missingRates: suspend (String) -> String,
)
