package com.music.spotui.cache

import java.util.ArrayDeque

/**
 * Rolling-window bandwidth budget for background/speculative cache work.
 * Separate caps for unmetered (Wi-Fi) and metered (cellular) connections.
 */
class BackgroundBudget(
    private val windowMs: Long = 60 * 60 * 1000L,
    private val wifiBytesPerWindow: Long = 250L * 1024L * 1024L,
    private val meteredBytesPerWindow: Long = 20L * 1024L * 1024L,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private data class Spend(val atMs: Long, val bytes: Long, val metered: Boolean)

    private val ledger = ArrayDeque<Spend>()

    @Synchronized
    fun canSpend(estimatedBytes: Long, metered: Boolean): Boolean {
        pruneLocked()
        val used = usedLocked(metered)
        val cap = if (metered) meteredBytesPerWindow else wifiBytesPerWindow
        return used + estimatedBytes <= cap
    }

    @Synchronized
    fun record(bytes: Long, metered: Boolean) {
        if (bytes <= 0L) return
        pruneLocked()
        ledger.addLast(Spend(clockMs(), bytes, metered))
    }

    @Synchronized
    fun remaining(metered: Boolean): Long {
        pruneLocked()
        val cap = if (metered) meteredBytesPerWindow else wifiBytesPerWindow
        return (cap - usedLocked(metered)).coerceAtLeast(0L)
    }

    @Synchronized
    fun reset() {
        ledger.clear()
    }

    private fun usedLocked(metered: Boolean): Long {
        var total = 0L
        for (entry in ledger) {
            if (entry.metered == metered) total += entry.bytes
        }
        return total
    }

    private fun pruneLocked() {
        val cutoff = clockMs() - windowMs
        while (ledger.isNotEmpty() && ledger.first().atMs < cutoff) {
            ledger.removeFirst()
        }
    }
}
