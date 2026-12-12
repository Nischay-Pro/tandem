@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.viewfinder.core.ImplementationMode
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation

@Composable
internal actual fun rememberCameraAccess(): CameraAccess {
    val context = LocalContext.current
    val focused = LocalWindowInfo.current.isWindowFocused
    var turnedDown by remember { mutableStateOf(false) }
    val hasCamera = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    val granted = remember(context, focused, turnedDown) { context.checkSelfPermission(CAMERA) == PackageManager.PERMISSION_GRANTED }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { turnedDown = !it }
    val status =
        when {
            !hasCamera -> CameraAccessStatus.UNAVAILABLE
            granted -> CameraAccessStatus.ALLOWED
            turnedDown -> CameraAccessStatus.DENIED
            else -> CameraAccessStatus.ASK
        }
    return CameraAccess(status) { if (status == CameraAccessStatus.DENIED) openAppInfo(context) else launcher.launch(CAMERA) }
}

@Composable
internal actual fun QrCodeCamera(
    onCode: (String) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val code = rememberUpdatedState(onCode)
    val unavailable = rememberUpdatedState(onUnavailable)
    var surfaceRequest by remember { mutableStateOf<SurfaceRequest?>(null) }
    LaunchedEffect(context, lifecycleOwner) {
        val provider =
            try {
                ProcessCameraProvider.awaitInstance(context)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                unavailable.value()
                return@LaunchedEffect
            }
        val main = Handler(Looper.getMainLooper())
        val executor = Executors.newSingleThreadExecutor()
        val preview = Preview.Builder().build().apply { setSurfaceProvider { surfaceRequest = it } }
        val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        analysis.setAnalyzer(executor, QrFrameReader { text -> main.post { code.value(text) } })
        try {
            val camera = if (hasBackCamera(provider)) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
            provider.bindToLifecycle(lifecycleOwner, camera, preview, analysis)
            awaitCancellation()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            unavailable.value()
        } finally {
            provider.unbind(preview, analysis)
            executor.shutdown()
            surfaceRequest = null
        }
    }
    Box(modifier) {
        surfaceRequest?.let { CameraXViewfinder(it, Modifier.fillMaxSize(), implementationMode = ImplementationMode.EMBEDDED) }
    }
}

@Composable
internal actual fun FullBrightness() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.hostWindow()
        val previous = window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window?.setBrightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL)
        onDispose { window?.setBrightness(previous) }
    }
}

private fun Window.setBrightness(brightness: Float) {
    attributes = attributes.apply { screenBrightness = brightness }
}

private fun hasBackCamera(provider: ProcessCameraProvider): Boolean =
    runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)

/** The window this view draws in: a sheet's own dialog window, or else the activity's. */
private fun View.hostWindow(): Window? {
    var current: Any? = this
    while (current != null) {
        if (current is DialogWindowProvider) return current.window
        current = (current as? View)?.parent
    }
    return context.activity()?.window
}

private tailrec fun Context.activity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }

/** Reads QR codes from the camera's brightness plane; a code is found at any angle, so frames aren't turned upright first. */
private class QrFrameReader(
    private val onCode: (String) -> Unit,
) : ImageAnalysis.Analyzer {
    private val reader = QRCodeReader()

    override fun analyze(image: ImageProxy) {
        image.use { frame ->
            val plane = frame.planes[0]
            val buffer = plane.buffer
            val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
            val source = PlanarYUVLuminanceSource(bytes, plane.rowStride, frame.height, 0, 0, frame.width, frame.height, false)
            val text =
                try {
                    reader.decode(BinaryBitmap(HybridBinarizer(source))).text
                } catch (_: ReaderException) {
                    null
                } finally {
                    reader.reset()
                }
            text?.let(onCode)
        }
    }
}

private const val CAMERA = Manifest.permission.CAMERA
