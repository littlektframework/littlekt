package com.littlekt.util

import com.littlekt.util.internal.clamp
import java.util.*

actual fun Double.toString(precision: Int): String =
    String.format(Locale.ENGLISH, "%.${precision.clamp(0, 12)}f", this)

actual fun epochMillis(): Long = System.currentTimeMillis()

/** The time [now] returns while a headless context drives the clock, or `NaN` to use the system. */
@Volatile internal var virtualNow: Double = Double.NaN

actual fun now(): Double {
    val time = virtualNow
    return if (time.isNaN()) System.nanoTime() / 1e6 else time
}
