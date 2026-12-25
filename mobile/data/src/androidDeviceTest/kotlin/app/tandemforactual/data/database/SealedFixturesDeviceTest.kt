package app.tandemforactual.data.database

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tandemforactual.data.actual.ActualDatabase
import java.io.File
import net.zetetic.database.sqlcipher.driver.SQLCipherDriver
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SealedFixturesDeviceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun theLibraryOpensEverySealedBudgetAnOlderVersionWrote() {
        System.loadLibrary("sqlcipher")
        val directory = context.cacheDir.resolve("sealed-fixtures").apply { deleteRecursively() }
        directory.mkdirs()
        try {
            checkSealedFixtures(
                directory = directory.path,
                write = { path, bytes -> File(path).writeBytes(bytes) },
                open = { path, rawKey -> ActualDatabase(SQLCipherDriver(rawKey.encodeToByteArray(), null, null).open(path)) },
            )
        } finally {
            directory.deleteRecursively()
        }
    }
}
