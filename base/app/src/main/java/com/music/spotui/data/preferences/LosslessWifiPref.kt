package com.music.spotui.data.preferences

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.myspoti.extensions.AudioStream

object LosslessWifiPref {
    private const val KEY = "lossless_wifi_only"
    var on by mutableStateOf(com.music.spotui.di.Graph.app
        .getSharedPreferences("settings_prefs", Context.MODE_PRIVATE).getBoolean(KEY, false))
        private set

    val restrictsLossless: Boolean
        get() = !AutoLosslessPref.on || (on && !com.music.spotui.data.DataSaver.wifi)

    fun allows(stream: AudioStream): Boolean = com.music.spotui.extensions.LosslessStreamingPolicy.allows(
        stream,
        wifiOnly = !AutoLosslessPref.on || on,
        wifi = AutoLosslessPref.on && com.music.spotui.data.DataSaver.wifi,
    )

    fun set(context: Context, enabled: Boolean) {
        on = enabled
        context.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE).edit().putBoolean(KEY, enabled).apply()
        networkChanged()
    }

    /** Run player mutations on its UI thread; data-source reads also check the live policy. */
    fun networkChanged() {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            com.music.spotui.extensions.Extensions.streamingPolicyChanged()
            com.music.spotui.di.LocalPlayer.streamingPolicyChanged()
        }
    }
}
