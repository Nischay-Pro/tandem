package app.tandemforactual.ui.core.format

/** Minutes after local midnight right now. */
internal expect fun platformMinuteOfDay(): Int

internal expect fun platformMillisUntilNextDay(): Long

internal expect fun platformIsoDateAtEpochMilliseconds(epochMilliseconds: Long): String

internal expect fun platformTodayIsoDate(): String
