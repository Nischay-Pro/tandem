package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.BYTES_PER_KILOBYTE
import app.tandemforactual.ui.core.BYTES_PER_MEGABYTE
import app.tandemforactual.ui.core.TENTHS_PER_UNIT
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_size_kb
import app.tandemforactual.ui.generated.resources.backup_size_mb

/** A file size in KB below a megabyte, otherwise in MB to one decimal place. */
internal fun fileSize(bytes: Long): UiText {
    if (bytes < BYTES_PER_MEGABYTE) {
        return uiText(Res.string.backup_size_kb, formatInteger((bytes + BYTES_PER_KILOBYTE - 1) / BYTES_PER_KILOBYTE))
    }
    val tenths = bytes * TENTHS_PER_UNIT / BYTES_PER_MEGABYTE
    return uiText(Res.string.backup_size_mb, "${tenths / TENTHS_PER_UNIT}.${tenths % TENTHS_PER_UNIT}")
}
