package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.format.NumberUnits.TENTHS_PER_UNIT
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_size_kb
import app.tandemforactual.ui.generated.resources.backup_size_mb

/** A file size in KB below a megabyte, otherwise in MB to one decimal place. */
internal fun fileSize(bytes: Long): UiText {
    if (bytes < MEGABYTE) return uiText(Res.string.backup_size_kb, formatInteger((bytes + KILOBYTE - 1) / KILOBYTE))
    val tenths = bytes * TENTHS_PER_UNIT / MEGABYTE
    return uiText(Res.string.backup_size_mb, "${tenths / TENTHS_PER_UNIT}.${tenths % TENTHS_PER_UNIT}")
}

private const val KILOBYTE = 1024L
private const val MEGABYTE = 1024L * 1024
