package com.music.spotui.data.preferences

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.spotui.di.Graph
import com.music.spotui.di.LocalPlayer

/** When upcoming extension tracks may be resolved and buffered ahead of playback. */
enum class PrefetchMode(val key: String) {
    OFF("off"),
    WIFI_ONLY("wifi"),
    ALWAYS("always");

    fun allows(metered: Boolean): Boolean = when (this) {
        OFF -> false
        WIFI_ONLY -> !metered
        ALWAYS -> true
    }

    companion object {
        const val MIN_DEPTH = 1
        const val MAX_DEPTH = 3
        const val DEFAULT_DEPTH = 2
        val DEPTH_CHOICES = listOf(1, 2, 3)

        fun parse(raw: String?): PrefetchMode =
            entries.firstOrNull { it.key == raw } ?: WIFI_ONLY

        fun clampDepth(value: Int): Int = value.coerceIn(MIN_DEPTH, MAX_DEPTH)
    }
}

/**
 * User preferences for multi-track queue prefetching (mode and lookahead depth).
 * Defaults to Wi-Fi only with a 2-track lookahead so transitions stay instant without
 * spending cellular data unexpectedly.
 */
object PrefetchPref {
    private const val PREFS = "settings_prefs"
    private const val KEY_MODE = "prefetch_mode"
    private const val KEY_DEPTH = "prefetch_depth"

    const val MIN_DEPTH = PrefetchMode.MIN_DEPTH
    const val MAX_DEPTH = PrefetchMode.MAX_DEPTH
    const val DEFAULT_DEPTH = PrefetchMode.DEFAULT_DEPTH
    val DEPTH_CHOICES = PrefetchMode.DEPTH_CHOICES

    var mode by mutableStateOf(
        PrefetchMode.parse(Graph.app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MODE, null))
    )
        private set

    var depth by mutableIntStateOf(
        PrefetchMode.clampDepth(Graph.app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_DEPTH, DEFAULT_DEPTH))
    )
        private set

    fun allows(metered: Boolean): Boolean = mode.allows(metered)

    fun setMode(context: Context, value: PrefetchMode) {
        if (mode == value) return
        mode = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_MODE, value.key).apply()
        notifyPlayer()
    }

    fun setDepth(context: Context, value: Int) {
        val clamped = PrefetchMode.clampDepth(value)
        if (depth == clamped) return
        depth = clamped
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_DEPTH, clamped).apply()
        notifyPlayer()
    }

    private fun notifyPlayer() {
        Handler(Looper.getMainLooper()).post { LocalPlayer.prefetchSettingsChanged() }
    }
}
