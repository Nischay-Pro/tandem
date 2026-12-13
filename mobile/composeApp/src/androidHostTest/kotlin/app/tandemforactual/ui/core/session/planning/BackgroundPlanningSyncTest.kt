package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningFolder
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.save
import app.tandemforactual.data.planning.savingsGoals
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.ui.MemoryCredentialStore
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.DurationUnit
import kotlin.time.toDuration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Background sync shares planning details through the device's chosen backend, and skips quietly when it can't. */
@RunWith(RobolectricTestRunner::class)
class BackgroundPlanningSyncTest {
    private class MemoryFolder : PlanningFolder {
        val files = linkedMapOf<String, ByteArray>()

        override suspend fun list() = files.keys.toList()

        override suspend fun read(name: String) = files[name]?.copyOf()

        override suspend fun write(
            name: String,
            bytes: ByteArray,
        ) {
            files[name] = bytes.copyOf()
        }

        override suspend fun delete(name: String) {
            files.remove(name)
        }
    }

    private val phone = newPlanningTestDatabase()
    private val tablet = newPlanningTestDatabase()
    private val folder = MemoryFolder()
    private val keys = MemoryCredentialStore()
    private val opened = mutableListOf<String>()
    private val folderChoice = mapOf(PlanningSyncBackend.KEY to "FOLDER", PlanningSyncBackend.FOLDER_KEY to "content://tree/Tandem")

    @AfterTest
    fun close() {
        phone.close()
        tablet.close()
    }

    private fun background(
        planningKeys: DeviceCredentialStore = keys,
        webDavPassword: () -> String? = { "secret" },
    ) = BackgroundPlanningSync(
        planningKeys,
        webDavPassword,
        openFolder = { location ->
            opened += location
            folder
        },
        timeLimit = 30.toDuration(DurationUnit.SECONDS),
        now = { 1_000L },
    )

    private fun run(
        database: TandemDatabase,
        preferences: Map<String, String> = folderChoice,
        sync: BackgroundPlanningSync = background(),
        writeLock: WriteLock = UnlockedWriteLock,
    ): PlanningSyncStatus? =
        runBlocking { sync.run(BackgroundPlanningBudget(TandemApiClient(), database, BUDGET, encrypted = false), preferences, writeLock) }

    private fun store(database: TandemDatabase) =
        PlanningStore(database.planningRecordDao(), BUDGET, PlanningCipher(PlanningKeyring(keys).key(BUDGET))) { 1_000L }

    @Test
    fun theChosenFolderCarriesChangesToAnotherDevice() {
        val goal = SavingsGoal("goal-1", "Holiday", 50_000, "EUR")
        runBlocking { store(phone).save(goal) }

        assertEquals(PlanningSyncStatus.SYNCED, run(phone))
        assertEquals(PlanningSyncStatus.SYNCED, run(tablet))

        assertEquals(listOf(goal), runBlocking { store(tablet).savingsGoals().first() })
        assertEquals(listOf("content://tree/Tandem", "content://tree/Tandem"), opened)
        val saved = runBlocking { AppPreferencesStore(tablet).read() }
        assertEquals(PlanningSyncStatus.SYNCED.name, saved["internal:planning-sync-status:$BUDGET"])
    }

    @Test
    fun nothingSyncsWhenPlanningSyncIsOff() {
        PlanningKeyring(keys).key(BUDGET)

        assertNull(run(phone, preferences = folderChoice + (PlanningSyncBackend.KEY to "OFF")))
        assertTrue(opened.isEmpty() && folder.files.isEmpty())
    }

    @Test
    fun nothingSyncsWhileTheBudgetIsReadOnly() {
        PlanningKeyring(keys).key(BUDGET)

        assertNull(run(phone, writeLock = WriteLock { ReadOnlyReason.LOCKED }))
        assertTrue(opened.isEmpty() && folder.files.isEmpty())
    }

    @Test
    fun aLockedOrMissingKeyIsLeftForTheApp() {
        val locked =
            object : DeviceCredentialStore {
                override fun read(): String = error("Locked until first unlock")

                override fun write(value: String) {
                    error("Locked until first unlock")
                }

                override fun clear() = Unit
            }

        assertNull(run(phone, sync = background(planningKeys = locked)))
        assertNull(run(phone))
        assertTrue(opened.isEmpty() && folder.files.isEmpty())
        assertNull(runBlocking { AppPreferencesStore(phone).read() }["internal:planning-sync-status:$BUDGET"])
    }

    @Test
    fun anUnreadableWebDavPasswordIsLeftForTheApp() {
        PlanningKeyring(keys).key(BUDGET)
        val webDav = mapOf(PlanningSyncBackend.KEY to "WEBDAV", AutomaticBackupSettings.WEBDAV_URL to "https://cloud.example/dav")

        assertNull(run(phone, preferences = webDav, sync = background(webDavPassword = { error("Locked") })))
    }

    private companion object {
        const val BUDGET = "budget-1"
    }
}
