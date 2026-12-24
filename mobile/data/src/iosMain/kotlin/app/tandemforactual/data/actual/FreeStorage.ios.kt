@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.tandemforactual.data.actual

import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSystemFreeSize
import platform.Foundation.NSNumber

internal actual fun freeStorageBytes(path: String): Long {
    val attributes = NSFileManager.defaultManager.attributesOfFileSystemForPath(path, null)
    return (attributes?.get(NSFileSystemFreeSize) as? NSNumber)?.longLongValue ?: Long.MAX_VALUE
}
