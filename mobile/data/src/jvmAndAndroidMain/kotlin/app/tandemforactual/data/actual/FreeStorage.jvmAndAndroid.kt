package app.tandemforactual.data.actual

import java.io.File

internal actual fun freeStorageBytes(path: String): Long =
    generateSequence(File(path)) { it.parentFile }.firstOrNull(File::exists)?.usableSpace ?: Long.MAX_VALUE
