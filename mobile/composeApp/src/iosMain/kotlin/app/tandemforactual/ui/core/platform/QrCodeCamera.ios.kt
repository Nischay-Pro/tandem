@file:Suppress("ktlint:standard:function-naming")
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureMetadataOutput
import platform.AVFoundation.AVCaptureMetadataOutputObjectsDelegateProtocol
import platform.AVFoundation.AVCaptureOutput
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMetadataMachineReadableCodeObject
import platform.AVFoundation.AVMetadataObjectTypeQRCode
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIView
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_queue_create

@Composable
internal actual fun rememberCameraAccess(): CameraAccess {
    var status by remember { mutableStateOf(cameraStatus()) }
    return CameraAccess(status) {
        when (status) {
            CameraAccessStatus.ASK -> {
                AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { _ ->
                    dispatch_async(dispatch_get_main_queue()) { status = cameraStatus() }
                }
            }

            CameraAccessStatus.DENIED -> {
                openAppSettings()
            }

            CameraAccessStatus.ALLOWED, CameraAccessStatus.UNAVAILABLE -> {
                Unit
            }
        }
    }
}

private fun cameraStatus(): CameraAccessStatus {
    if (AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo) == null) return CameraAccessStatus.UNAVAILABLE
    return when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
        AVAuthorizationStatusAuthorized -> CameraAccessStatus.ALLOWED
        AVAuthorizationStatusNotDetermined -> CameraAccessStatus.ASK
        else -> CameraAccessStatus.DENIED
    }
}

@Composable
internal actual fun QrCodeCamera(
    onCode: (String) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier,
) {
    val code = rememberUpdatedState(onCode)
    val unavailable = rememberUpdatedState(onUnavailable)
    val scanner = remember { QrCodeScanner({ code.value(it) }) { unavailable.value() } }
    DisposableEffect(scanner) {
        scanner.start()
        onDispose { scanner.stop() }
    }
    UIKitView(factory = { scanner.view }, modifier = modifier)
}

@Composable
internal actual fun FullBrightness() {
    DisposableEffect(Unit) {
        val screen = activeWindowScene()?.screen
        val previous = screen?.brightness
        screen?.brightness = 1.0
        onDispose { if (screen != null && previous != null) screen.brightness = previous }
    }
}

/** A capture session that reads QR codes, shown through a preview layer that fills its view. */
private class QrCodeScanner(
    private val onCode: (String) -> Unit,
    private val onUnavailable: () -> Unit,
) : NSObject(),
    AVCaptureMetadataOutputObjectsDelegateProtocol {
    private val session = AVCaptureSession()
    private val queue = dispatch_queue_create("app.tandemforactual.qr-camera", null)
    private val previewLayer = AVCaptureVideoPreviewLayer(session = session).apply { videoGravity = AVLayerVideoGravityResizeAspectFill }
    val view: UIView = CameraPreviewView(previewLayer)
    private var configured = false

    fun start() {
        if (!configured) configured = configure()
        if (!configured) {
            onUnavailable()
            return
        }
        dispatch_async(queue) { session.startRunning() }
    }

    fun stop() {
        dispatch_async(queue) { session.stopRunning() }
    }

    private fun configure(): Boolean {
        val device = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo) ?: return false
        val input = AVCaptureDeviceInput.deviceInputWithDevice(device, null) ?: return false
        val output = AVCaptureMetadataOutput()
        if (!session.canAddInput(input) || !session.canAddOutput(output)) return false
        session.addInput(input)
        session.addOutput(output)
        output.setMetadataObjectsDelegate(this, dispatch_get_main_queue())
        output.metadataObjectTypes = listOfNotNull(AVMetadataObjectTypeQRCode)
        return true
    }

    override fun captureOutput(
        output: AVCaptureOutput,
        didOutputMetadataObjects: List<*>,
        fromConnection: AVCaptureConnection,
    ) {
        didOutputMetadataObjects
            .filterIsInstance<AVMetadataMachineReadableCodeObject>()
            .firstNotNullOfOrNull { it.stringValue }
            ?.let(onCode)
    }
}

private class CameraPreviewView(
    private val previewLayer: AVCaptureVideoPreviewLayer,
) : UIView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    init {
        layer.addSublayer(previewLayer)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        previewLayer.setFrame(bounds)
    }
}
