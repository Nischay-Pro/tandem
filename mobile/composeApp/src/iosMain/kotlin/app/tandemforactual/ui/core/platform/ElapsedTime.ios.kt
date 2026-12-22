package app.tandemforactual.ui.core.platform

import kotlin.time.DurationUnit
import kotlin.time.toDuration
import kotlinx.cinterop.ExperimentalForeignApi
import platform.posix.CLOCK_MONOTONIC_RAW
import platform.posix.clock_gettime_nsec_np

/** The raw monotonic clock goes on while iOS sleeps; the uptime clocks don't. */
@OptIn(ExperimentalForeignApi::class)
internal actual fun elapsedMillisSinceBoot(): Long =
    clock_gettime_nsec_np(CLOCK_MONOTONIC_RAW.toUInt()).toLong().toDuration(DurationUnit.NANOSECONDS).inWholeMilliseconds
