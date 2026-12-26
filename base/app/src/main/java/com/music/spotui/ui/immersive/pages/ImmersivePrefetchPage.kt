package com.music.spotui.ui.immersive.pages

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.myspoti.engine.R
import com.music.spotui.data.preferences.PrefetchMode
import com.music.spotui.data.preferences.PrefetchPref
import com.music.spotui.ui.components.prefetchDepthLabel
import com.music.spotui.ui.components.prefetchModeLabel

/** Immersive Settings subpage for queue prefetch mode and lookahead depth. */
@Composable
internal fun ImmersivePrefetchPage(back: () -> Unit) {
    val ctx = LocalContext.current
    val mode = PrefetchPref.mode
    val depth = PrefetchPref.depth
    val modeItems = listOf(
        PrefetchMode.OFF to R.string.settings_prefetch_mode_off_detail,
        PrefetchMode.WIFI_ONLY to R.string.settings_prefetch_mode_wifi_detail,
        PrefetchMode.ALWAYS to R.string.settings_prefetch_mode_always_detail,
    )
    ImmersivePage(title = stringResource(R.string.settings_prefetch_title), onBack = back) {
        immersiveGroup("mode", footerRes = R.string.settings_prefetch_detail) {
            modeItems.forEach { (choice, detailRes) ->
                row {
                    ImmersiveChoiceRow(
                        title = prefetchModeLabel(choice),
                        selected = mode == choice,
                        detail = stringResource(detailRes),
                        onClick = { PrefetchPref.setMode(ctx, choice) },
                    )
                }
            }
        }
        if (mode != PrefetchMode.OFF) {
            immersiveGroup(
                "depth",
                headerRes = R.string.settings_prefetch_depth_title,
                footerRes = R.string.settings_prefetch_depth_detail,
            ) {
                PrefetchPref.DEPTH_CHOICES.forEach { count ->
                    row {
                        ImmersiveChoiceRow(
                            title = prefetchDepthLabel(count),
                            selected = depth == count,
                            onClick = { PrefetchPref.setDepth(ctx, count) },
                        )
                    }
                }
            }
        }
    }
}
