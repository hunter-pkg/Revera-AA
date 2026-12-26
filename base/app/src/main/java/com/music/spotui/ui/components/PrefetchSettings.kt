package com.music.spotui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myspoti.engine.R
import com.music.spotui.data.preferences.PrefetchMode
import com.music.spotui.data.preferences.PrefetchPref
import com.music.spotui.ui.theme.AppAccent
import com.music.spotui.ui.theme.AppMuted
import com.music.spotui.ui.theme.AppText
import com.music.spotui.ui.theme.tone

@Composable
internal fun prefetchModeLabel(mode: PrefetchMode): String = when (mode) {
    PrefetchMode.OFF -> stringResource(R.string.settings_prefetch_mode_off)
    PrefetchMode.WIFI_ONLY -> stringResource(R.string.settings_prefetch_mode_wifi)
    PrefetchMode.ALWAYS -> stringResource(R.string.settings_prefetch_mode_always)
}

@Composable
internal fun prefetchDepthLabel(depth: Int): String = when (depth) {
    1 -> stringResource(R.string.settings_prefetch_depth_one)
    else -> stringResource(R.string.settings_prefetch_depth_many, depth)
}

/** Compact summary shown on settings links (e.g. "Wi-Fi only · 2 tracks" or "Off"). */
@Composable
internal fun prefetchSummary(): String {
    val mode = PrefetchPref.mode
    if (mode == PrefetchMode.OFF) return prefetchModeLabel(mode)
    return "${prefetchModeLabel(mode)} · ${prefetchDepthLabel(PrefetchPref.depth)}"
}

/** Classic Settings controls for multi-track queue prefetch mode and lookahead depth. */
@Composable
internal fun ClassicPrefetchSettings() {
    val ctx = LocalContext.current
    val mode = PrefetchPref.mode
    val depth = PrefetchPref.depth
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text(stringResource(R.string.settings_prefetch_title), color = AppText, fontSize = 16.sp)
        Text(
            stringResource(R.string.settings_prefetch_detail),
            color = AppMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 10.dp),
        ) {
            for (choice in PrefetchMode.entries) {
                val selected = mode == choice
                Text(
                    prefetchModeLabel(choice),
                    color = if (selected) Color.Black else AppText,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) AppAccent else tone(0xFF2A2A2A))
                        .clickable { PrefetchPref.setMode(ctx, choice) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        if (mode != PrefetchMode.OFF) {
            Text(
                stringResource(R.string.settings_prefetch_depth_title),
                color = AppMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 12.dp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                for (count in PrefetchPref.DEPTH_CHOICES) {
                    val selected = depth == count
                    Text(
                        prefetchDepthLabel(count),
                        color = if (selected) Color.Black else AppText,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) AppAccent else tone(0xFF2A2A2A))
                            .clickable { PrefetchPref.setDepth(ctx, count) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}
