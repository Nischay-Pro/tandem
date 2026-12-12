package app.tandemforactual.data.planning

import app.tandemforactual.data.database.closeDatabase
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** A cloud-synced folder in memory: some files are only names until they download, and access can be lost. */
private class CloudFiles : DeviceFolderFiles {
    val files = linkedMapOf<String, ByteArray>()
    val cloudOnly = mutableSetOf<String>()
    val downloads = mutableListOf<String>()
    var problem: PlanningFolderProblem? = null

    override fun problem() = problem

    override fun names() = files.keys.toList()

    override fun downloaded(name: String) = name !in cloudOnly

    override fun startDownload(name: String) {
        downloads += name
    }

    override fun read(name: String) = files[name]?.copyOf()

    override fun write(
        name: String,
        bytes: ByteArray,
    ) {
        files[name] = bytes.copyOf()
    }

    override fun delete(name: String) {
        files.remove(name)
    }
}

class DevicePlanningFolderTest {
    @Test
    fun readsWritesListsAndDeletesFiles(): Unit =
        runBlocking {
            val files = CloudFiles()
            val folder = DevicePlanningFolder(files)
            folder.write("a", byteArrayOf(1))

            assertEquals(listOf("a"), folder.list())
            assertContentEquals(byteArrayOf(1), folder.read("a"))
            folder.delete("a")
            assertNull(folder.read("a"))
        }

    @Test
    fun aFileStillInTheCloudStartsDownloadingAndIsNotReadyYet(): Unit =
        runBlocking {
            val files = CloudFiles().apply { files["a"] = byteArrayOf(1) }
            files.cloudOnly += "a"
            val folder = DevicePlanningFolder(files)

            assertFailsWith<PlanningFileNotReadyException> { folder.read("a") }
            assertEquals(listOf("a"), files.downloads)
            files.cloudOnly.clear()
            assertContentEquals(byteArrayOf(1), folder.read("a"))
        }

    @Test
    fun aLostPermissionOrAMissingFolderStopsEveryStep(): Unit =
        runBlocking {
            val files = CloudFiles()
            val folder = DevicePlanningFolder(files)
            for (problem in PlanningFolderProblem.entries) {
                files.problem = problem
                assertEquals(problem, assertFailsWith<PlanningFolderException> { folder.list() }.problem)
                assertEquals(problem, assertFailsWith<PlanningFolderException> { folder.read("a") }.problem)
                assertEquals(problem, assertFailsWith<PlanningFolderException> { folder.write("a", byteArrayOf()) }.problem)
                assertEquals(problem, assertFailsWith<PlanningFolderException> { folder.delete("a") }.problem)
            }
        }

    @Test
    fun aBatchStillDownloadingIsReadOnALaterSyncAndAKeyStillDownloadingWaits(): Unit =
        runBlocking {
            val files = CloudFiles()
            val key = PlanningCipher.newKey()
            val phone = FolderPlanningTransport(DevicePlanningFolder(files), "b", { key }, MemoryFolderState())
            val db = planningDatabase()
            val tabletTransport = FolderPlanningTransport(DevicePlanningFolder(files), "b", { key }, MemoryFolderState())
            val sync = PlanningSync(db.planningRecordDao(), "b", tabletTransport) { 2_000L }
            try {
                val sealed = SealedPlanningMessage("2026-01-01T00:00:00.000Z-0000-0000000000000001", "c", ByteArray(12), byteArrayOf(1))
                phone.send(listOf(sealed))
                val batch = files.files.keys.single()
                files.cloudOnly += batch

                assertEquals(emptyList<SealedPlanningMessage>(), tabletTransport.messages(-1).messages)
                files.cloudOnly.clear()
                assertEquals(listOf("c"), tabletTransport.messages(0).messages.map { it.cell })

                assertNull(phone.key())
                assertTrue(phone.putKey(PlanningKeys.wrap(key, ByteArray(32) { 1 }, "b", PlanningKeyWrapping.RECOVERY_KEY), null))
                files.cloudOnly += files.files.keys.single { it.endsWith(".key") }
                assertFailsWith<PlanningFileNotReadyException> {
                    sync.agreeOnKey(
                        key,
                        ByteArray(32) { 1 },
                        PlanningKeyWrapping.RECOVERY_KEY,
                    )
                }
            } finally {
                db.closeDatabase()
            }
        }
}
