package app.tandemforactual.android

import android.content.Context
import app.tandemforactual.data.database.AndroidActualBudgetFiles
import net.zetetic.database.sqlcipher.driver.SQLCipherDriver

/** Budget copies that keep encrypted budgets in SQLCipher, as the app and its background work both need them. */
internal fun sealedBudgetFiles(context: Context): AndroidActualBudgetFiles =
    AndroidActualBudgetFiles(context, sealedDriver = { rawKey -> sqlCipherDriver(rawKey.encodeToByteArray()) })

/** A SQLCipher driver, loading the native library the first time an encrypted budget is opened. */
internal fun sqlCipherDriver(rawKey: ByteArray): SQLCipherDriver {
    SqlCipherLibrary.load()
    return SQLCipherDriver(rawKey, null, null)
}

private object SqlCipherLibrary {
    init {
        System.loadLibrary("sqlcipher")
    }

    fun load() = Unit
}
