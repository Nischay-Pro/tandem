package app.tandemforactual.data.database

import androidx.room3.Room
import androidx.room3.RoomDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask

private const val SQLITE_OK = 0
private const val SQLITE_NOTADB = 26

/** iOS gave Tandem no Application Support folder, so there's nowhere on the device to keep its data. */
class ApplicationSupportUnavailableException : IllegalStateException("Application Support folder unavailable")

@OptIn(ExperimentalForeignApi::class)
private fun applicationSupportDirectory(): NSURL =
    NSFileManager.defaultManager.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    ) ?: throw ApplicationSupportUnavailableException()

private fun NSURL.requirePath(): String = path ?: throw ApplicationSupportUnavailableException()

fun tandemDatabasePath(): String = "${applicationSupportDirectory().requirePath()}/tandem.db"

@OptIn(ExperimentalForeignApi::class)
fun tandemDatabaseBuilder(): RoomDatabase.Builder<TandemDatabase> {
    val supportDirectory = applicationSupportDirectory()
    val applicationSupportPath = supportDirectory.requirePath()
    supportDirectory.setResourceValue(
        true,
        forKey = "NSURLIsExcludedFromBackupKey",
        error = null,
    )
    val databasePath = tandemDatabasePath()
    val fileProtectionAttributes =
        mapOf<Any?, Any?>("NSFileProtectionKey" to "NSFileProtectionCompleteUntilFirstUserAuthentication")
    NSFileManager.defaultManager.setAttributes(
        fileProtectionAttributes,
        ofItemAtPath = applicationSupportPath,
        error = null,
    )
    listOf(databasePath, "$databasePath-wal", "$databasePath-shm")
        .filter(NSFileManager.defaultManager::fileExistsAtPath)
        .forEach { path ->
            NSFileManager.defaultManager.setAttributes(
                fileProtectionAttributes,
                ofItemAtPath = path,
                error = null,
            )
        }
    return Room.databaseBuilder<TandemDatabase>(name = databasePath)
}

/** Path for an encrypted budget database; readable after the first unlock so background sync can use it while locked. */
fun encryptedTandemDatabasePath(fileName: String): String = "${applicationSupportDirectory().requirePath()}/$fileName"

@OptIn(ExperimentalForeignApi::class)
fun encryptedTandemDatabaseBuilder(path: String): RoomDatabase.Builder<TandemDatabase> {
    val protection = mapOf<Any?, Any?>("NSFileProtectionKey" to "NSFileProtectionCompleteUntilFirstUserAuthentication")
    if (!NSFileManager.defaultManager.fileExistsAtPath(path)) {
        NSFileManager.defaultManager.createFileAtPath(path, contents = null, attributes = protection)
    }
    listOf(path, "$path-wal", "$path-shm")
        .filter(NSFileManager.defaultManager::fileExistsAtPath)
        .forEach { NSFileManager.defaultManager.setAttributes(protection, ofItemAtPath = it, error = null) }
    return Room.databaseBuilder<TandemDatabase>(name = path)
}

@OptIn(ExperimentalForeignApi::class)
fun deleteEncryptedTandemDatabase(path: String) {
    listOf(path, "$path-wal", "$path-shm", "$path-journal")
        .filter(NSFileManager.defaultManager::fileExistsAtPath)
        .forEach { NSFileManager.defaultManager.removeItemAtPath(it, error = null) }
}

/** iOS couldn't read the encrypted budget's file, so the key may still be right. */
class EncryptedDatabaseUnavailableException(
    val resultCode: Int,
) : IllegalStateException("Encrypted budget unavailable ($resultCode)")

/**
 * Opens an existing encrypted budget, or returns null when [rawKey] doesn't unlock it; throws
 * [EncryptedDatabaseUnavailableException] when the file can't be read at all.
 */
fun unlockEncryptedTandemDatabase(
    path: String,
    rawKey: String,
): TandemDatabase? {
    val driver = SqlCipherDriver(rawKey)
    return when (val code = driver.unlockResultCode(path) and 0xff) {
        SQLITE_OK -> openTandemDatabase(encryptedTandemDatabaseBuilder(path), driver)
        SQLITE_NOTADB -> null
        else -> throw EncryptedDatabaseUnavailableException(code)
    }
}

/** Why this version can't open the encrypted budget at [path], or null; also null when [rawKey] doesn't unlock it. */
fun encryptedDatabaseProblem(
    path: String,
    rawKey: String,
): DatabaseProblem? = databaseProblem(path, SqlCipherDriver(rawKey))

fun createEncryptedTandemDatabase(
    path: String,
    rawKey: String,
): TandemDatabase {
    deleteEncryptedTandemDatabase(path)
    return openTandemDatabase(encryptedTandemDatabaseBuilder(path), SqlCipherDriver(rawKey))
}
