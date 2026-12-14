package app.tandemforactual.wear

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import app.tandemforactual.wear.data.QuickAddDelivery
import app.tandemforactual.wear.data.WatchText
import app.tandemforactual.wear.tiles.LeftToSpendTileService
import app.tandemforactual.wear.tiles.NextBillTileService
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class WearManifestTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theWatchAppNeedsThePhoneApp() {
        val info = context.packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)

        assertTrue(info.metaData.containsKey("com.google.android.wearable.standalone"))
        assertFalse(info.metaData.getBoolean("com.google.android.wearable.standalone", true))
    }

    @Test
    fun theWatchAppSharesThePhoneAppsId() {
        assertTrue(context.packageName.startsWith("app.tandemforactual.android"))
    }

    @Test
    fun tilesOnlyBindForTheSystem() {
        listOf(LeftToSpendTileService::class.java, NextBillTileService::class.java).forEach {
            val service = context.packageManager.getServiceInfo(ComponentName(context, it), 0)
            assertEquals("com.google.android.wearable.permission.BIND_TILE_PROVIDER", service.permission)
        }
    }

    @Test
    fun thePhoneCanReachTheDataService() {
        val intent =
            Intent("com.google.android.gms.wearable.DATA_CHANGED")
                .setData(Uri.parse("wear://phone/tandem/summary"))
                .setPackage(context.packageName)

        assertEquals(1, context.packageManager.queryIntentServices(intent, 0).size)
    }

    @Test
    fun theWatchReachesThePhoneWithNearbyDevicesOnly() {
        val requested =
            context.packageManager
                .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
                .requestedPermissions
                .orEmpty()
                .toSet()

        assertTrue(Manifest.permission.BLUETOOTH_CONNECT in requested)
        val forbidden =
            requested.filter {
                "LOCATION" in it || it == Manifest.permission.BLUETOOTH_SCAN || it == Manifest.permission.BLUETOOTH_ADMIN ||
                    it == Manifest.permission.BLUETOOTH_ADVERTISE
            }
        assertEquals(emptyList<String>(), forbidden)
    }

    @Test
    fun theLegacyBluetoothPermissionStopsAtAndroid11() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val legacy =
            Regex(
                """<uses-permission\s+android:name="android.permission.BLUETOOTH"\s+android:maxSdkVersion="(\d+)"""",
            ).find(manifest)

        assertEquals("30", legacy?.groupValues?.get(1))
        assertFalse("BLUETOOTH_SCAN" in manifest || "BLUETOOTH_ADMIN" in manifest || "LOCATION" in manifest)
    }

    @Test
    fun theTilesAddReachesAnAppThatIsAlreadyOpen() {
        val activity = context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)

        assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, activity.launchMode)
        assertTrue(MainActivity.opensQuickAdd(Intent().putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_QUICK_ADD)))
        assertFalse(MainActivity.opensQuickAdd(Intent()))
        assertFalse(MainActivity.opensQuickAdd(null))
    }

    @Test
    fun aFullWatchSaysSoInsteadOfClaimingTheEntryWasSaved() {
        assertEquals("Watch is full", WatchText.deliveryTitle(context.resources, QuickAddDelivery.FULL))
        assertTrue(WatchText.deliveryDetail(context.resources, QuickAddDelivery.FULL).orEmpty().contains("add this again"))
        assertEquals("Saved on the watch", WatchText.deliveryTitle(context.resources, QuickAddDelivery.SAVED))
        assertEquals("Sent to your phone", WatchText.deliveryTitle(context.resources, QuickAddDelivery.SENT))
        assertNull(WatchText.deliveryDetail(context.resources, QuickAddDelivery.SENT))
    }
}
