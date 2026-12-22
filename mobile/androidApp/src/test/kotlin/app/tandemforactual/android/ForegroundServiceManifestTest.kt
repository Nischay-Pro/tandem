package app.tandemforactual.android

import android.Manifest
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ForegroundServiceManifestTest {
    private val context = RuntimeEnvironment.getApplication()
    private val packageInfo =
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES)
    private val typePermissions =
        mapOf(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE to Manifest.permission.FOREGROUND_SERVICE,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE to Manifest.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE to Manifest.permission.FOREGROUND_SERVICE_SPECIAL_USE,
        )

    @Test
    fun everyForegroundServiceTypeHasItsPermission() {
        val requested = packageInfo.requestedPermissions.orEmpty().toSet()
        val types =
            packageInfo.services
                .orEmpty()
                .map { it.foregroundServiceType }
                .filter { it != 0 }
                .toSet()

        assertEquals(emptySet<Int>(), types - typePermissions.keys)
        assertEquals(emptyList<String>(), types.map { typePermissions.getValue(it) }.filterNot { it in requested })
        assertTrue(Manifest.permission.FOREGROUND_SERVICE in requested)
    }
}
