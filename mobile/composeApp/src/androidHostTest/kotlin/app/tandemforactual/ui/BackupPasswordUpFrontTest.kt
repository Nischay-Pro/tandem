package app.tandemforactual.ui

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.BudgetBackupFile
import app.tandemforactual.data.planning.PickedBackup
import app.tandemforactual.ui.core.session.BackupSecrets
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.export.BackupEncryption
import app.tandemforactual.ui.feature.export.BackupFlow
import kotlin.io.path.createTempFile
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupPasswordUpFrontTest {
    @Test
    fun anEncryptedBudgetsBackupAsksForItsPasswordBeforeRestoring(): Unit =
        runBlocking {
            val secrets = BackupSecrets(MemoryCredentialStore(), MemoryCredentialStore())
            val metadata = """{"id":"budget-1","budgetName":"Household","budgetEncrypted":true}"""
            val file = createTempFile(suffix = ".backup").toFile()
            file.writeBytes(BudgetBackupFile.build(TEST_DATABASE, metadata, null, null))
            coroutineScope {
                val flow =
                    BackupFlow(
                        AppState(),
                        TandemMobileSession(TandemApiClient(), null, { 100L }),
                        this,
                        BackupEncryption(secrets, false),
                        { _, _, _ -> },
                        {},
                    )
                flow.onPicked(PickedBackup.Copied(file.path))
                while (flow.pendingRestore == null) delay(10)

                assertTrue(flow.needsBudgetPassword)
                assertNull(flow.restoreError)
                flow.cancelRestore()
            }
        }
}
