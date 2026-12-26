package com.music.spotui.cache

import android.content.Context
import android.os.Build
import android.os.PowerManager

/**
 * Throttles background cache prefetching based on Android thermal status (API 29+).
 */
class ThermalGuard(
    private val statusProvider: () -> Int,
) {
    enum class Level {
        /** Normal headroom - prefetch at full concurrency. */
        FULL,
        /** Slightly warm - allow single-stream prefetch only. */
        REDUCED,
        /** Hot - pause speculative prefetching until cooled. */
        PAUSED,
    }

    fun level(): Level = when (statusProvider()) {
        PowerManager.THERMAL_STATUS_NONE,
        PowerManager.THERMAL_STATUS_LIGHT -> Level.FULL
        PowerManager.THERMAL_STATUS_MODERATE -> Level.REDUCED
        else -> Level.PAUSED
    }

    fun allowsPrefetch(): Boolean = level() != Level.PAUSED

    fun recommendedConcurrency(maxConcurrency: Int): Int = when (level()) {
        Level.FULL -> maxConcurrency.coerceAtLeast(1)
        Level.REDUCED -> 1
        Level.PAUSED -> 0
    }

    companion object {
        fun fromContext(context: Context): ThermalGuard {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            return ThermalGuard {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
                    runCatching { pm.currentThermalStatus }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)
                } else {
                    PowerManager.THERMAL_STATUS_NONE
                }
            }
        }
    }
}
