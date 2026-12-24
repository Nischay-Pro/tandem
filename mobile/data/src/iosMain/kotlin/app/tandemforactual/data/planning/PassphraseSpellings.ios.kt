@file:OptIn(kotlinx.cinterop.BetaInteropApi::class)

package app.tandemforactual.data.planning

import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.decomposedStringWithCanonicalMapping
import platform.Foundation.precomposedStringWithCanonicalMapping

internal actual fun String.composedForm(): String = NSString.create(string = this).precomposedStringWithCanonicalMapping

internal actual fun String.decomposedForm(): String = NSString.create(string = this).decomposedStringWithCanonicalMapping
