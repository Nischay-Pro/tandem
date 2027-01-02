package app.tandemforactual.ui.feature.sync

import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_sync_folder_access_lost_detail
import app.tandemforactual.ui.generated.resources.planning_sync_folder_full_detail
import app.tandemforactual.ui.generated.resources.planning_sync_folder_missing_detail
import app.tandemforactual.ui.generated.resources.planning_sync_folder_rejected_detail
import app.tandemforactual.ui.generated.resources.planning_sync_folder_waiting_detail
import app.tandemforactual.ui.generated.resources.planning_sync_storage_full_detail
import app.tandemforactual.ui.generated.resources.planning_sync_waiting_detail
import app.tandemforactual.ui.generated.resources.planning_sync_webdav_waiting_detail
import app.tandemforactual.ui.generated.resources.sync_center_extension_off
import app.tandemforactual.ui.generated.resources.sync_center_extension_off_detail
import app.tandemforactual.ui.generated.resources.sync_center_extension_storage_full
import app.tandemforactual.ui.generated.resources.sync_center_extension_turned_off
import app.tandemforactual.ui.generated.resources.sync_center_extension_turned_off_detail
import app.tandemforactual.ui.generated.resources.sync_center_extension_waiting
import app.tandemforactual.ui.generated.resources.sync_center_extension_waiting_folder
import app.tandemforactual.ui.generated.resources.sync_center_extension_waiting_webdav
import app.tandemforactual.ui.generated.resources.sync_center_folder_access_lost
import app.tandemforactual.ui.generated.resources.sync_center_folder_full
import app.tandemforactual.ui.generated.resources.sync_center_folder_missing
import app.tandemforactual.ui.generated.resources.sync_center_folder_rejected
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.compose.resources.StringResource

class PlanningSyncRowMappingTest {
    @Test
    fun folderStatusesKeepTheirOwnTitlesAndDetails() {
        assertRowMapping(
            PlanningSyncStatus.FOLDER_FULL,
            Res.string.sync_center_folder_full,
            Res.string.planning_sync_folder_full_detail,
        )
        assertRowMapping(
            PlanningSyncStatus.FOLDER_REJECTED,
            Res.string.sync_center_folder_rejected,
            Res.string.planning_sync_folder_rejected_detail,
        )
        assertRowMapping(
            PlanningSyncStatus.FOLDER_ACCESS_LOST,
            Res.string.sync_center_folder_access_lost,
            Res.string.planning_sync_folder_access_lost_detail,
        )
        assertRowMapping(
            PlanningSyncStatus.FOLDER_MISSING,
            Res.string.sync_center_folder_missing,
            Res.string.planning_sync_folder_missing_detail,
        )
        assertRowMapping(
            PlanningSyncStatus.STORAGE_FULL,
            Res.string.sync_center_extension_storage_full,
            Res.string.planning_sync_storage_full_detail,
        )
    }

    @Test
    fun offAndWaitingCopyReflectTheSelectedBackend() {
        assertEquals(
            Res.string.sync_center_extension_turned_off,
            planningSyncRowTitle(PlanningSyncStatus.OFF, PlanningSyncBackend.OFF),
        )
        assertEquals(
            Res.string.sync_center_extension_turned_off_detail,
            planningSyncRowDetail(PlanningSyncStatus.OFF, PlanningSyncBackend.OFF),
        )
        assertEquals(
            Res.string.sync_center_extension_off,
            planningSyncRowTitle(PlanningSyncStatus.OFF, PlanningSyncBackend.GATEWAY),
        )
        assertEquals(
            Res.string.sync_center_extension_off_detail,
            planningSyncRowDetail(PlanningSyncStatus.OFF, PlanningSyncBackend.GATEWAY),
        )

        assertEquals(
            Res.string.sync_center_extension_waiting_webdav,
            planningSyncRowTitle(PlanningSyncStatus.WAITING, PlanningSyncBackend.WEBDAV),
        )
        assertEquals(
            Res.string.planning_sync_webdav_waiting_detail,
            planningSyncRowDetail(PlanningSyncStatus.WAITING, PlanningSyncBackend.WEBDAV),
        )
        assertEquals(
            Res.string.sync_center_extension_waiting_folder,
            planningSyncRowTitle(PlanningSyncStatus.WAITING, PlanningSyncBackend.FOLDER),
        )
        assertEquals(
            Res.string.planning_sync_folder_waiting_detail,
            planningSyncRowDetail(PlanningSyncStatus.WAITING, PlanningSyncBackend.FOLDER),
        )
        assertEquals(
            Res.string.sync_center_extension_waiting,
            planningSyncRowTitle(PlanningSyncStatus.WAITING, PlanningSyncBackend.GATEWAY),
        )
        assertEquals(
            Res.string.planning_sync_waiting_detail,
            planningSyncRowDetail(PlanningSyncStatus.WAITING, PlanningSyncBackend.GATEWAY),
        )
    }

    private fun assertRowMapping(
        status: PlanningSyncStatus,
        title: StringResource,
        detail: StringResource,
    ) {
        assertEquals(title, planningSyncRowTitle(status, PlanningSyncBackend.GATEWAY))
        assertEquals(detail, planningSyncRowDetail(status, PlanningSyncBackend.GATEWAY))
    }
}
