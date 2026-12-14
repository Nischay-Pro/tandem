package app.tandemforactual.android.watch

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.FeatureInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import app.tandemforactual.watch.link.linkServiceUuid
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class WatchLinkManifestTest {
    private val context = RuntimeEnvironment.getApplication()
    private val packageInfo =
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS or PackageManager.GET_CONFIGURATIONS)
    private val requested = packageInfo.requestedPermissions.orEmpty().toList()

    @Test
    fun theWatchLinkNeverAsksForLocationScanningOrAdmin() {
        val forbidden =
            listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADMIN, Manifest.permission.BLUETOOTH_ADVERTISE)

        assertEquals(emptyList<String>(), requested.filter { "LOCATION" in it || it in forbidden })
    }

    @Test
    fun theWatchLinkAsksOnlyToConnectAndStayConnected() {
        val needed =
            listOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.FOREGROUND_SERVICE,
                Manifest.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE,
                Manifest.permission.REQUEST_OBSERVE_COMPANION_DEVICE_PRESENCE,
                Manifest.permission.REQUEST_COMPANION_START_FOREGROUND_SERVICES_FROM_BACKGROUND,
            )

        assertEquals(needed, needed.filter { it in requested })
    }

    @Test
    fun companionSetupIsOptional() {
        val feature = packageInfo.reqFeatures.orEmpty().single { it.name == PackageManager.FEATURE_COMPANION_DEVICE_SETUP }

        assertEquals(0, feature.flags and FeatureInfo.FLAG_REQUIRED)
    }

    @Test
    fun onlyTheSystemCanBindTheCompanionService() {
        val intent = Intent("android.companion.CompanionDeviceService").setPackage(context.packageName)
        val services = context.packageManager.queryIntentServices(intent, 0).map { it.serviceInfo }

        assertEquals(listOf(WatchCompanionService::class.java.name), services.map { it.name })
        assertEquals(Manifest.permission.BIND_COMPANION_DEVICE_SERVICE, services.single().permission)
    }

    @Test
    fun theFallbackServiceIsAPrivateConnectedDeviceService() {
        val service = context.packageManager.getServiceInfo(ComponentName(context, WatchLinkService::class.java), 0)

        assertFalse(service.exported)
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE, service.foregroundServiceType)
    }

    @Test
    fun eachBuildListensOnItsOwnServiceRecord() {
        val release = linkServiceUuid("app.tandemforactual.android")

        assertEquals(UUID.fromString("e7351971-a7d5-3936-8b11-07cd8a40aa5d"), release)
        assertNotEquals(release, linkServiceUuid("app.tandemforactual.android.nightly"))
        assertNotEquals(release, linkServiceUuid("app.tandemforactual.android.localtest"))
    }
}
