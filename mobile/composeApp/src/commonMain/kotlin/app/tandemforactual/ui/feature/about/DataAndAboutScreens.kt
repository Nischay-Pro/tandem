@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.about
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.about_library_androidx_activity
import app.tandemforactual.ui.generated.resources.about_library_bouncy_castle
import app.tandemforactual.ui.generated.resources.about_library_camerax
import app.tandemforactual.ui.generated.resources.about_library_compose
import app.tandemforactual.ui.generated.resources.about_library_compose_icons
import app.tandemforactual.ui.generated.resources.about_library_coroutines
import app.tandemforactual.ui.generated.resources.about_library_cryptography
import app.tandemforactual.ui.generated.resources.about_library_kotlin
import app.tandemforactual.ui.generated.resources.about_library_ktor
import app.tandemforactual.ui.generated.resources.about_library_litert
import app.tandemforactual.ui.generated.resources.about_library_lucide
import app.tandemforactual.ui.generated.resources.about_library_paddleocr
import app.tandemforactual.ui.generated.resources.about_library_qrcode_kotlin
import app.tandemforactual.ui.generated.resources.about_library_room
import app.tandemforactual.ui.generated.resources.about_library_serialization
import app.tandemforactual.ui.generated.resources.about_library_splashscreen
import app.tandemforactual.ui.generated.resources.about_library_sqlcipher
import app.tandemforactual.ui.generated.resources.about_library_thesvg
import app.tandemforactual.ui.generated.resources.about_library_windowmanager
import app.tandemforactual.ui.generated.resources.about_library_workmanager
import app.tandemforactual.ui.generated.resources.about_library_zxing
import org.jetbrains.compose.resources.StringResource

internal data class OpenSourceLibrary(
    val name: String,
    val purpose: StringResource,
    val license: String,
)

internal val OPEN_SOURCE_LIBRARIES =
    listOf(
        OpenSourceLibrary("Kotlin", Res.string.about_library_kotlin, "Apache-2.0"),
        OpenSourceLibrary("kotlinx.coroutines", Res.string.about_library_coroutines, "Apache-2.0"),
        OpenSourceLibrary("kotlinx.serialization", Res.string.about_library_serialization, "Apache-2.0"),
        OpenSourceLibrary("Compose Multiplatform", Res.string.about_library_compose, "Apache-2.0"),
        OpenSourceLibrary("Ktor", Res.string.about_library_ktor, "Apache-2.0"),
        OpenSourceLibrary("cryptography-kotlin", Res.string.about_library_cryptography, "Apache-2.0"),
        OpenSourceLibrary("Bouncy Castle", Res.string.about_library_bouncy_castle, "MIT"),
        OpenSourceLibrary("SQLCipher", Res.string.about_library_sqlcipher, "BSD-3-Clause"),
        OpenSourceLibrary("AndroidX Room and SQLite", Res.string.about_library_room, "Apache-2.0"),
        OpenSourceLibrary("AndroidX Activity, Fragment and Biometric", Res.string.about_library_androidx_activity, "Apache-2.0"),
        OpenSourceLibrary("AndroidX WorkManager", Res.string.about_library_workmanager, "Apache-2.0"),
        OpenSourceLibrary("AndroidX WindowManager", Res.string.about_library_windowmanager, "Apache-2.0"),
        OpenSourceLibrary("AndroidX SplashScreen and ProfileInstaller", Res.string.about_library_splashscreen, "Apache-2.0"),
        OpenSourceLibrary("LiteRT", Res.string.about_library_litert, "Apache-2.0"),
        OpenSourceLibrary("PaddleOCR PP-OCRv6", Res.string.about_library_paddleocr, "Apache-2.0"),
        OpenSourceLibrary("QRCode-Kotlin", Res.string.about_library_qrcode_kotlin, "MIT"),
        OpenSourceLibrary("ZXing", Res.string.about_library_zxing, "Apache-2.0"),
        OpenSourceLibrary("AndroidX CameraX", Res.string.about_library_camerax, "Apache-2.0"),
        OpenSourceLibrary("Compose Icons", Res.string.about_library_compose_icons, "MIT"),
        OpenSourceLibrary("Lucide", Res.string.about_library_lucide, "ISC"),
        OpenSourceLibrary("TheSVG", Res.string.about_library_thesvg, "MIT"),
    )
