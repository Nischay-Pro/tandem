package app.tandemforactual.data.store

import java.time.LocalDate

internal actual fun deviceTodayIsoDate(): String = LocalDate.now().toString()
