package com.music.spotui.data.preferences

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Controls automatic lossless streaming, queue preloading, and pre-buffered handoff. */
object AutoLosslessPref {
    private const val KEY = "auto_lossless"
    var on by mutableStateOf(com.music.spotui.di.Graph.app
        .getSharedPreferences("settings_prefs", Context.MODE_PRIVATE).getBoolean(KEY, true))
        private set

    fun set(context: Context, enabled: Boolean) {
        if (on == enabled) return
        on = enabled
        context.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE).edit().putBoolean(KEY, enabled).apply()
        LosslessWifiPref.networkChanged()
    }
}
