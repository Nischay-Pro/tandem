package app.tandemforactual.android

import androidx.work.NetworkType
import app.tandemforactual.ui.core.session.QueuedWebDavBackup
import app.tandemforactual.ui.core.session.SyncNetwork
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class AutomaticBackupSchedulerTest {
    @Test
    fun folderBackupsRunWithoutANetwork() {
        val request = AutomaticBackupScheduler.periodicRequest(24)

        assertEquals(NetworkType.NOT_REQUIRED, request.workSpec.constraints.requiredNetworkType)
        assertEquals(TimeUnit.HOURS.toMillis(6), request.workSpec.intervalDuration)
    }

    @Test
    fun aFirstCheckRunsOnceAfterTheChoicesAreSaved() {
        val request = AutomaticBackupScheduler.firstBackupRequest()

        assertFalse(request.workSpec.isPeriodic)
        assertEquals(TimeUnit.SECONDS.toMillis(5), request.workSpec.initialDelay)
        assertEquals(AutomaticBackupWorker::class.java.name, request.workSpec.workerClassName)
        assertEquals(NetworkType.NOT_REQUIRED, request.workSpec.constraints.requiredNetworkType)
    }

    @Test
    fun backupsAreCheckedFourTimesPerIntervalAndAtMostHourly() {
        assertEquals(42L, AutomaticBackupScheduler.checkHours(168))
        assertEquals(180L, AutomaticBackupScheduler.checkHours(720))
        assertEquals(1L, AutomaticBackupScheduler.checkHours(2))
    }

    @Test
    fun wifiOnlyWebDavUploadsWaitForAnUnmeteredNetwork() {
        val request = AutomaticBackupScheduler.uploadRequest(SyncNetwork.WIFI)

        assertEquals(NetworkType.UNMETERED, request.workSpec.constraints.requiredNetworkType)
        assertFalse(request.workSpec.isPeriodic)
    }

    @Test
    fun wifiOrMobileDataWebDavUploadsNeedAnyConnection() {
        val request = AutomaticBackupScheduler.uploadRequest(SyncNetwork.ANY)

        assertEquals(NetworkType.CONNECTED, request.workSpec.constraints.requiredNetworkType)
        assertEquals(NetworkType.CONNECTED, AutomaticBackupScheduler.networkType(SyncNetwork.MOBILE_DATA))
    }

    @Test
    fun aQueuedUploadKeepsTheNewestBackupUntilCleared() {
        val pending = PendingWebDavUpload(createTempDirectory().toFile().resolve("upload"))
        assertNull(pending.read())

        pending.write(QueuedWebDavBackup("old.zip", "b1", "Home"), byteArrayOf(1))
        pending.write(QueuedWebDavBackup("new.tandembackup", "b1", "Home\nand away"), byteArrayOf(2, 3))

        val newest = QueuedWebDavBackup("new.tandembackup", "b1", "Home\nand away")
        assertEquals(newest, pending.read())
        val (upload, content) = checkNotNull(pending.readWithContent())
        assertEquals(newest, upload)
        assertArrayEquals(byteArrayOf(2, 3), content)
        pending.clear()
        assertNull(pending.read())
        assertNull(pending.readWithContent())
    }

    @Test
    fun finishingAnOldUploadKeepsABackupQueuedDuringIt() {
        val pending = PendingWebDavUpload(createTempDirectory().toFile().resolve("upload"))
        val old = QueuedWebDavBackup("old.tandembackup", "b1", "Home")
        val new = QueuedWebDavBackup("new.tandembackup", "b1", "Home")
        pending.write(old, byteArrayOf(1))
        pending.write(new, byteArrayOf(2))

        pending.clearIfStill(old)

        assertEquals(new, pending.read())
        pending.clearIfStill(new)
        assertNull(pending.read())
    }
}
