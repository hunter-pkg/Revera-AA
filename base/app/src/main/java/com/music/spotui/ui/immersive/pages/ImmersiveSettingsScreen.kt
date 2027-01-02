package com.music.spotui.ui.immersive.pages

import androidx.compose.foundation.layout.Column

import com.music.spotui.ui.immersive.sheets.ImmersiveAlertDialog
import com.music.spotui.data.preferences.TransitionPref.Mode as TransitionMode
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.myspoti.engine.R
import app.myspoti.engine.VolumeLevel
import com.music.spotui.data.preferences.DownloadQuality
import com.music.spotui.data.preferences.StreamingQuality
import com.music.spotui.data.preferences.getDownloadQuality
import com.music.spotui.data.preferences.getStreamingQuality
import com.music.spotui.data.preferences.setDownloadQuality
import com.music.spotui.data.preferences.setStreamingQuality
import com.music.spotui.di.NativeAudio
import com.music.spotui.ui.components.normalizeVolumeChoices
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.look.rememberReduceMotion
import com.music.spotui.ui.navigation.Routes
import com.music.spotui.ui.screens.installedRoute
import com.music.spotui.ui.screens.shareDiagnosticReport
import kotlinx.coroutines.launch

/** Where the Immersive Settings are: the list of categories, one category, or a choice inside it. */
internal enum class SettingsPage { Root, Playback, Prefetch, Sources, Lyrics, StreamingWifi, StreamingCell, Crossfade, NormalizeVolume, Downloads, DownloadQuality, Storage, Data, Display, Widgets, Look, Rotation, Language, LyricsLanguage, App, Accounts, Library, Wallpaper, Themes }

private val StreamingChoices = listOf(
    Triple(StreamingQuality.AUTO, R.string.quality_streaming_auto, R.string.quality_streaming_auto_detail),
    Triple(StreamingQuality.LOW, R.string.quality_streaming_low, R.string.quality_streaming_low_detail),
    Triple(StreamingQuality.NORMAL, R.string.quality_streaming_normal, R.string.quality_streaming_normal_detail),
    Triple(StreamingQuality.HIGH, R.string.quality_streaming_high, R.string.quality_streaming_high_detail),
    // Offered with a Premium account only (see the page below).
    Triple(StreamingQuality.VERY_HIGH, R.string.quality_streaming_very_high, R.string.quality_streaming_very_high_detail),
)

private val DownloadChoices = listOf(
    Triple(DownloadQuality.OFF, R.string.quality_download_off, R.string.quality_download_off_detail),
    Triple(DownloadQuality.SMALL, R.string.quality_download_small, R.string.quality_download_small_detail),
    Triple(DownloadQuality.CD, R.string.quality_download_cd, R.string.quality_download_cd_detail),
    Triple(DownloadQuality.HI_RES, R.string.quality_download_hires, R.string.quality_download_hires_detail),
    Triple(DownloadQuality.ASK, R.string.quality_download_ask, R.string.quality_download_ask_detail),
)

/**
 * Settings of the Immersive look, replacing the Classic `SettingsScreen`: the same preferences
 * and actions (every switch writes through the same stores) as iOS-style inset groups, one page
 * per category and one for each choice (quality, language, look...). A pushed page slides in on a
 * spring and back leaves it; with "reduce motion" they cross-fade.
 */
@Composable
fun ImmersiveSettingsScreen(navController: NavController) {
    val context = LocalContext.current
    var normalizationLevel by remember { mutableStateOf(NativeAudio.normalizationLevel) }
    // The pages pushed so far, so back pops one before it leaves Settings.
    // Saved by name, so a recreation (a language change, say) keeps the page the user is on.
    val stack = rememberSaveable(
        saver = listSaver(
            save = { list -> list.map { it.name } },
            restore = { names -> names.map { SettingsPage.valueOf(it) }.toMutableStateList() },
        ),
    ) { mutableStateListOf<SettingsPage>() }
    val page = stack.lastOrNull() ?: SettingsPage.Root
    val reduce = rememberReduceMotion()
    var pushing by remember { mutableStateOf(true) }
    val pop: () -> Unit = { pushing = false; stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = stack.isNotEmpty(), onBack = pop)
    val open: (SettingsPage) -> Unit = { pushing = true; stack += it }
    val back: () -> Unit = { if (stack.isNotEmpty()) pop() else navController.popBackStack() }
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            when {
                reduce -> fadeIn(tween(com.music.spotui.ui.immersive.motion.ImmersiveMotion.FADE_MS)) togetherWith fadeOut(tween(com.music.spotui.ui.immersive.motion.ImmersiveMotion.FADE_MS))
                !pushing ->
                    (slideInHorizontally(tween(com.music.spotui.ui.immersive.motion.ImmersiveMotion.MEDIUM_MS)) { -it / 3 } + fadeIn(tween(com.music.spotui.ui.immersive.motion.ImmersiveMotion.MEDIUM_MS))) togetherWith
                        (slideOutHorizontally(tween(com.music.spotui.ui.immersive.motion.ImmersiveMotion.MEDIUM_MS)) { it } + fadeOut(tween(160)))
                else ->
                    (slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset(1, 1))) { it } + fadeIn(tween(160))) togetherWith
                        (slideOutHorizontally(tween(com.music.spotui.ui.immersive.motion.ImmersiveMotion.MEDIUM_MS)) { -it / 3 } + fadeOut(tween(com.music.spotui.ui.immersive.motion.ImmersiveMotion.MEDIUM_MS)))
            }
        },
        label = "settings pages",
    ) { p ->
        when (p) {
            SettingsPage.Root -> SettingsRoot(navController, open, back)
            SettingsPage.Playback -> PlaybackPage(navController, open, back, normalizationLevel)
            SettingsPage.Prefetch -> ImmersivePrefetchPage(back)
            SettingsPage.Sources -> SourcesPage(navController, back)
            SettingsPage.Lyrics -> LyricsPage(open, back)
            SettingsPage.StreamingWifi -> StreamingPage(cellular = false, back)
            SettingsPage.StreamingCell -> StreamingPage(cellular = true, back)
            SettingsPage.Crossfade -> CrossfadePage(back)
            SettingsPage.NormalizeVolume -> NormalizeVolumePage(normalizationLevel, back) {
                normalizationLevel = it
                NativeAudio.setNormalizationLevel(context, it)
            }
            SettingsPage.Downloads -> DownloadsPage(navController, open, back)
            SettingsPage.DownloadQuality -> DownloadQualityPage(back)
            SettingsPage.Storage -> StoragePage(back)
            SettingsPage.Data -> DataPage(back)
            SettingsPage.Display -> DisplayPage(open, back)
            SettingsPage.Widgets -> WidgetsPage(back)
            SettingsPage.Look -> LookPage(back)
            SettingsPage.Rotation -> RotationPage(back)
            SettingsPage.Language -> LanguagePage(back)
            SettingsPage.LyricsLanguage -> LyricsLanguagePage(back)
            SettingsPage.App -> AppPage(navController, back)
            SettingsPage.Accounts -> AccountsPage(back)
            SettingsPage.Library -> LibraryPage(navController, back)
            SettingsPage.Wallpaper -> WallpaperPage(back)
            SettingsPage.Themes -> ThemesPage(back)
        }
    }
}

@Composable
private fun SettingsRoot(navController: NavController, open: (SettingsPage) -> Unit, back: () -> Unit) {
    val registry by com.music.spotui.extensions.Extensions.registry.collectAsStateWithLifecycle()
    val withSettings = registry.extensions.mapNotNull { e ->
        com.music.spotui.extensions.Extensions.manifest(e.id)?.settings?.takeIf { it.isNotEmpty() }?.let { e to it }
    }
    val crossfade = com.music.spotui.data.preferences.CrossfadePref.seconds
    val audioLine = com.music.spotui.ui.screens.sourceLineSummary(app.myspoti.extensions.Action.AUDIO_SOURCE)
    // The search button: a field over the page, the rows of every page it finds, a tap opens one.
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = query != null) { query = null }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    ImmersivePage(
        title = stringResource(R.string.settings_title), onBack = back,
        actions = {
            com.music.spotui.ui.immersive.shell.ImmersiveBarAction(
                Icons.Rounded.Search, stringResource(R.string.settings_search), onClick = { query = if (query == null) "" else null },
            )
        },
    ) {
        query?.let { q ->
            immersiveBlock("search") {
                com.music.spotui.ui.immersive.components.ImmersiveSearchField(
                    query = q, onQueryChange = { query = it }, onSubmit = {}, focusRequester = focus,
                    placeholder = stringResource(R.string.settings_search_hint),
                )
                androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            }
            if (q.isNotBlank()) {
                val hits = com.music.spotui.ui.screens.SettingsSearch.search(com.music.spotui.ui.screens.SettingsSearch.immersive, q) { ctx.getString(it) }
                if (hits.isEmpty()) immersiveBlock("search:none") { Text(stringResource(R.string.settings_search_empty), style = com.music.spotui.ui.immersive.Immersive.Subhead) }
                immersiveGroup("search:hits") {
                    hits.forEach { h ->
                        row {
                            ImmersiveGroupRow(
                                stringResource(h.title), detail = if (h.detail != 0) stringResource(h.detail) else null, chevron = true,
                                onClick = { query = null; open(SettingsPage.valueOf(h.place)) },
                            )
                        }
                    }
                }
                return@ImmersivePage
            }
        }
        // Where the music comes from, first: the music account (the library, the recommendations)
        // and the sources that play and download; then how it is listened to; then the app itself.
        immersiveGroup("music") {
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.accounts_title), detail = com.music.spotui.ui.components.switchAccountDetail(),
                    icon = Icons.Rounded.Person, chevron = true, onClick = { open(SettingsPage.Accounts) },
                )
            }
            row {
                ImmersiveGroupRow(stringResource(R.string.settings_sources_tab), icon = Icons.Rounded.Extension, chevron = true,
                    detail = audioLine ?: stringResource(R.string.settings_sources_detail), onClick = { open(SettingsPage.Sources) })
            }
        }
        immersiveGroup("root") {
            row { ImmersiveGroupRow(stringResource(R.string.settings_section_playback), icon = Icons.Rounded.PlayArrow, chevron = true, onClick = { open(SettingsPage.Playback) }) }
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.settings_transitions_title), icon = Icons.Rounded.GraphicEq, chevron = true,
                    value = transitionValue(crossfade), onClick = { open(SettingsPage.Crossfade) },
                )
            }
            row { ImmersiveGroupRow(stringResource(R.string.settings_section_library), icon = Icons.Rounded.LibraryMusic, chevron = true, onClick = { open(SettingsPage.Library) }) }
            row { ImmersiveGroupRow(stringResource(R.string.settings_section_downloads), icon = Icons.Rounded.Download, chevron = true, onClick = { open(SettingsPage.Downloads) }) }
            row { ImmersiveGroupRow(stringResource(R.string.settings_section_lyrics), icon = Icons.Rounded.Lyrics, chevron = true, onClick = { open(SettingsPage.Lyrics) }) }
        }
        immersiveGroup("more") {
            row { ImmersiveGroupRow(stringResource(R.string.settings_section_display), icon = Icons.Rounded.Palette, chevron = true, onClick = { open(SettingsPage.Display) }) }
            row { ImmersiveGroupRow(stringResource(R.string.settings_section_widgets), icon = Icons.Rounded.Widgets, chevron = true, onClick = { open(SettingsPage.Widgets) }) }
            row { ImmersiveGroupRow(stringResource(R.string.settings_section_data), icon = Icons.Rounded.SignalCellularAlt, chevron = true, onClick = { open(SettingsPage.Data) }) }
            row { ImmersiveGroupRow(stringResource(R.string.settings_section_storage), icon = Icons.Rounded.Storage, chevron = true, onClick = { open(SettingsPage.Storage) }) }
            row { ImmersiveGroupRow(stringResource(R.string.settings_section_app), icon = Icons.Rounded.Info, chevron = true, onClick = { open(SettingsPage.App) }) }
        }
    }
}

/** Off, a crossfade of N s or AutoMix: the value of the Transitions rows. */
@Composable
private fun transitionValue(crossfade: Int): String = when (com.music.spotui.data.preferences.TransitionPref.mode) {
    com.music.spotui.data.preferences.TransitionPref.Mode.AUTOMIX -> stringResource(R.string.settings_automix_title)
    com.music.spotui.data.preferences.TransitionPref.Mode.CROSSFADE -> stringResource(R.string.settings_transition_crossfade_value, crossfade)
    com.music.spotui.data.preferences.TransitionPref.Mode.OFF -> stringResource(R.string.settings_crossfade_off)
}

/**
 * The sources, on a page of their own (they were at the bottom of Playback and of Downloads):
 * which extension plays first and which downloads first, the extensions' own settings, and
 * the list of extensions.
 */
@Composable
private fun SourcesPage(navController: NavController, back: () -> Unit) {
    val registry by com.music.spotui.extensions.Extensions.registry.collectAsStateWithLifecycle()
    val withSettings = registry.extensions.mapNotNull { e ->
        com.music.spotui.extensions.Extensions.manifest(e.id)?.settings?.takeIf { it.isNotEmpty() }?.let { e to it }
    }
    val none = com.music.spotui.extensions.Extensions.sources(app.myspoti.extensions.Action.AUDIO_SOURCE).isEmpty() &&
        com.music.spotui.extensions.Extensions.sources(app.myspoti.extensions.Action.DOWNLOAD_SOURCE).isEmpty()
    ImmersivePage(title = stringResource(R.string.settings_sources_tab), onBack = back) {
        sourcesGroup(app.myspoti.extensions.Action.AUDIO_SOURCE, navController)
        sourcesGroup(app.myspoti.extensions.Action.DOWNLOAD_SOURCE, navController)
        // Where searches, albums and artists come from: the metadata providers, in their order.
        immersiveGroup("metadata", headerRes = R.string.metadata_title, footerRes = R.string.metadata_footer) {
            row {
                com.music.spotui.ui.screens.MetadataOrderList(ImmersiveSourceLook, rowPadding = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
        // The installed extensions that declare settings, each opening its page.
        immersiveGroup("extension-settings", headerRes = if (withSettings.isEmpty()) null else R.string.ext_settings_header) {
            withSettings.forEach { (e, settings) ->
                row {
                    ImmersiveGroupRow(
                        e.name, detail = settings.joinToString { it.label }, chevron = true,
                        onClick = { navController.navigate(installedRoute(e.id)) },
                    )
                }
            }
        }
        immersiveGroup("extensions", footerRes = if (none) R.string.settings_sources_none else null) {
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.extensions_title), detail = stringResource(R.string.extensions_row_detail),
                    icon = Icons.Rounded.Extension, chevron = true,
                    onClick = { navController.navigate(Routes.Extensions.route) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Playback

private val ImmersiveSourceLook = com.music.spotui.ui.screens.SourceLook(
    Immersive.Text, Immersive.TextSecondary, Immersive.Accent, Immersive.BodyStrong, Immersive.Caption)

/** The order a source action asks extensions in, as a card ([com.music.spotui.ui.screens.SourceOrderList]); nothing without any such extension. */
private fun androidx.compose.foundation.lazy.LazyListScope.sourcesGroup(action: app.myspoti.extensions.Action, navController: NavController) {
    if (action != app.myspoti.extensions.Action.AUDIO_SOURCE && com.music.spotui.extensions.Extensions.sources(action).isEmpty()) return
    val audio = action == app.myspoti.extensions.Action.AUDIO_SOURCE
    immersiveGroup("sources:${action.key}",
        headerRes = if (audio) R.string.sources_audio_title else R.string.sources_download_title,
        footerRes = if (audio) R.string.sources_audio_footer else R.string.sources_download_footer) {
        row {
            com.music.spotui.ui.screens.SourceOrderList(action, withAccount = audio, look = ImmersiveSourceLook,
                onOpen = { navController.navigate(com.music.spotui.ui.screens.installedRoute(it)) },
                rowPadding = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }
}

/** Where the order of [action] is now: one row, with that order in a line, to the Sources page. */
private fun androidx.compose.foundation.lazy.LazyListScope.sourcesLink(action: app.myspoti.extensions.Action, open: (SettingsPage) -> Unit) {
    if (action != app.myspoti.extensions.Action.AUDIO_SOURCE && com.music.spotui.extensions.Extensions.sources(action).isEmpty()) return
    immersiveGroup("sources-link:${action.key}") {
        row {
            ImmersiveGroupRow(
                stringResource(if (action == app.myspoti.extensions.Action.AUDIO_SOURCE) R.string.sources_audio_title else R.string.sources_download_title),
                detail = com.music.spotui.ui.screens.sourceLineSummary(action), chevron = true, onClick = { open(SettingsPage.Sources) },
            )
        }
    }
}

@Composable
private fun PlaybackPage(navController: NavController, open: (SettingsPage) -> Unit, back: () -> Unit, normalizationLevel: VolumeLevel?) {
    val ctx = LocalContext.current
    val wifi = getStreamingQuality(ctx, false)
    val cell = getStreamingQuality(ctx, true)
    val label = { q: StreamingQuality -> StreamingChoices.first { it.first == q }.second }
    var headsetSkip by remember { mutableStateOf(app.myspoti.host.android.PlaybackService.skipsOnEpisodes(ctx)) }
    var keepPlaying by remember { mutableStateOf(app.myspoti.host.android.PlaybackService.keepsPlayingOnClose(ctx)) }
    val crossfade = com.music.spotui.data.preferences.CrossfadePref.seconds
    // The first source of the audio order, when it is an extension announcing settings here:
    // they show, and Spotify's quality (kept, still used for what Spotify plays) leaves the screen.
    val registry by com.music.spotui.extensions.Extensions.registry.collectAsStateWithLifecycle()
    // A source picked in the player for this session leads too ([com.music.spotui.extensions.SessionSource]).
    val session by com.music.spotui.extensions.Extensions.sessionSource.collectAsStateWithLifecycle()
    val ext = remember(registry, session) { com.music.spotui.extensions.Extensions.sectionPlacement(app.myspoti.extensions.SettingSection.PLAYBACK) }
    val extHeader = ext?.let { stringResource(R.string.ext_section_settings, it.name) }
    val premium by app.myspoti.spotify.AccountPlan.premium.collectAsState()
    val cellular = com.music.spotui.data.DataSaver.metered
    var profileTick by remember { mutableStateOf(0) }
    val outputTiers = remember(premium) {
        buildList<StreamingQuality?> {
            add(null)
            add(StreamingQuality.LOW)
            add(StreamingQuality.NORMAL)
            add(StreamingQuality.HIGH)
            if (premium == true) add(StreamingQuality.VERY_HIGH)
        }
    }
    ImmersivePage(title = stringResource(R.string.settings_section_playback), onBack = back) {
        immersiveGroup("volume_playback") {
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.volume_pause_zero_title),
                    detail = stringResource(R.string.volume_pause_zero_detail),
                    checked = com.music.spotui.di.VolumePlayback.pauseAtZero,
                    onChecked = { com.music.spotui.di.VolumePlayback.setPause(it) },
                )
            }
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.volume_resume_positive_title),
                    detail = stringResource(R.string.volume_resume_positive_detail),
                    checked = com.music.spotui.di.VolumePlayback.resumeAboveZero,
                    onChecked = { com.music.spotui.di.VolumePlayback.setResume(it) },
                )
            }
        }
        immersiveGroup("lossless_wifi") {
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.auto_lossless_title),
                    checked = com.music.spotui.data.preferences.AutoLosslessPref.on,
                    onChecked = { com.music.spotui.data.preferences.AutoLosslessPref.set(ctx, it) },
                    detail = stringResource(R.string.auto_lossless_detail),
                )
            }
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.lossless_wifi_only_title),
                    checked = com.music.spotui.data.preferences.LosslessWifiPref.on,
                    onChecked = { com.music.spotui.data.preferences.LosslessWifiPref.set(ctx, it) },
                    detail = stringResource(R.string.lossless_wifi_only_detail),
                )
            }
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.settings_prefetch_title),
                    detail = stringResource(R.string.settings_prefetch_detail),
                    value = com.music.spotui.ui.components.prefetchSummary(),
                    chevron = true,
                    onClick = { open(SettingsPage.Prefetch) },
                )
            }
        }
        immersiveGroup("wait_extensions") {
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.wait_extensions_title),
                    checked = com.music.spotui.data.preferences.ExtensionStartupPref.waitForExtensions,
                    onChecked = { com.music.spotui.data.preferences.ExtensionStartupPref.set(ctx, it) },
                    detail = stringResource(R.string.wait_extensions_detail),
                )
            }
        }
        if (ext != null && extHeader != null) extensionSectionGroup(ext, extHeader)
        immersiveGroup("quality", footerRes = R.string.quality_streaming_detail) {
            row { ImmersiveGroupRow(stringResource(R.string.quality_streaming_wifi_title), value = stringResource(label(wifi)), chevron = true, onClick = { open(SettingsPage.StreamingWifi) }) }
            row { ImmersiveGroupRow(stringResource(R.string.quality_streaming_cell_title), value = stringResource(label(cell)), chevron = true, onClick = { open(SettingsPage.StreamingCell) }) }
        }
        if (ext?.hidesAppQuality != true) {
            immersiveGroup("output_profiles", headerRes = R.string.output_profiles_title, footerRes = R.string.output_profiles_detail) {
                listOf(
                    com.music.spotui.ui.components.AudioRoute.Kind.USB_DAC to R.string.nerd_output_usb,
                    com.music.spotui.ui.components.AudioRoute.Kind.WIRED to R.string.nerd_output_wired,
                    com.music.spotui.ui.components.AudioRoute.Kind.BLUETOOTH to R.string.nerd_output_bluetooth,
                    com.music.spotui.ui.components.AudioRoute.Kind.SPEAKER to R.string.nerd_output_speaker,
                ).forEach { (kind, titleRes) ->
                    row {
                        val current = remember(profileTick, cellular) {
                            com.music.spotui.data.preferences.getOutputStreamingQuality(ctx, kind, cellular)
                        }
                        val valueText = current?.let { stringResource(label(it)) } ?: stringResource(R.string.output_profile_default)
                        ImmersiveGroupRow(
                            title = stringResource(titleRes),
                            value = valueText,
                            onClick = {
                                val idx = outputTiers.indexOf(current)
                                val next = outputTiers[(idx + 1) % outputTiers.size]
                                com.music.spotui.data.preferences.setOutputStreamingQuality(ctx, kind, next, cellular)
                                profileTick++
                            },
                        )
                    }
                }
            }
        }
        immersiveGroup("playback") {
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_autoplay_title),
                    checked = com.music.spotui.data.preferences.AutoplayPref.on,
                    onChecked = { com.music.spotui.data.preferences.AutoplayPref.set(ctx, it) },
                    detail = stringResource(R.string.settings_autoplay_detail),
                )
            }
            if (com.music.spotui.di.YtmRuntime.chosen) row {
                ImmersiveSwitchRow(
                    stringResource(R.string.ytm_continue_after_playlist_title),
                    checked = com.music.spotui.data.preferences.YtmPlaylistAutoplayPref.on,
                    onChecked = { com.music.spotui.data.preferences.YtmPlaylistAutoplayPref.set(ctx, it) },
                    detail = stringResource(R.string.ytm_continue_after_playlist_detail),
                )
            }
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.settings_normalize_volume_title),
                    detail = stringResource(R.string.settings_normalize_volume_detail),
                    value = stringResource(normalizeVolumeChoices.getValue(normalizationLevel)),
                    chevron = true, onClick = { open(SettingsPage.NormalizeVolume) },
                )
            }
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.music_during_calls_title),
                    checked = com.music.spotui.data.preferences.MusicDuringCallsPref.on,
                    onChecked = { com.music.spotui.data.preferences.MusicDuringCallsPref.set(ctx, it) },
                    detail = stringResource(R.string.music_during_calls_detail),
                )
            }
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.myspoti_shuffle_title),
                    checked = com.music.spotui.data.preferences.AppShufflePref.on,
                    onChecked = { com.music.spotui.data.preferences.AppShufflePref.set(ctx, it) },
                    detail = stringResource(R.string.myspoti_shuffle_detail),
                )
            }
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.settings_transitions_title), detail = stringResource(R.string.settings_transitions_detail),
                    value = transitionValue(crossfade),
                    chevron = true, onClick = { open(SettingsPage.Crossfade) },
                )
            }
            // The local player's equalizer, speed and silence skipping (never Spotify's own songs).
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.equalizer_title), detail = stringResource(R.string.equalizer_settings_detail),
                    value = com.music.spotui.data.preferences.EqualizerPref.takeIf { it.enabled }?.let { pref ->
                        pref.autoEqName.takeIf { pref.autoEqEnabled } ?: stringResource(com.music.spotui.ui.screens.eqPresetLabel(pref.preset))
                    },
                    chevron = true, onClick = { navController.navigate(Routes.Equalizer.route) },
                )
            }
        }
        // What keeps the music going and what the headset buttons do.
        immersiveGroup("controls", headerRes = R.string.settings_section_controls) {
            row {
                var nativeAudio by remember { mutableStateOf(com.music.spotui.di.NativeAudio.enabled) }
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_native_audio_title), checked = nativeAudio,
                    onChecked = { nativeAudio = it; com.music.spotui.di.NativeAudio.set(ctx, it) },
                    detail = stringResource(R.string.settings_native_audio_detail),
                )
            }
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_keep_playing_title), checked = keepPlaying,
                    onChecked = { keepPlaying = it; app.myspoti.host.android.PlaybackService.setKeepsPlayingOnClose(ctx, it) },
                    detail = stringResource(R.string.settings_keep_playing_detail),
                )
            }
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_headset_skip_title), checked = headsetSkip,
                    onChecked = { headsetSkip = it; app.myspoti.host.android.PlaybackService.setSkipsOnEpisodes(ctx, it) },
                    detail = stringResource(R.string.settings_headset_skip_detail),
                )
            }
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_immediate_previous_title),
                    checked = com.music.spotui.data.preferences.ImmediatePreviousPref.on,
                    onChecked = { com.music.spotui.data.preferences.ImmediatePreviousPref.set(ctx, it) },
                    detail = stringResource(R.string.settings_immediate_previous_detail),
                )
            }
            row {
                var carAutoPlay by remember { mutableStateOf(app.myspoti.host.android.PlaybackService.autoPlayOnCarConnect(ctx)) }
                ImmersiveSwitchRow(
                    "Auto-play on Android Auto connect", checked = carAutoPlay,
                    onChecked = { carAutoPlay = it; app.myspoti.host.android.PlaybackService.setAutoPlayOnCarConnect(ctx, it) },
                    detail = "Start playback immediately when Android Auto connects",
                )
            }
        }
        sourcesLink(app.myspoti.extensions.Action.AUDIO_SOURCE, open)
    }
}

/** The library: what it shows (local files, Live Radio, hidden songs), new releases, and podcasts' SponsorBlock. */
@Composable
private fun LibraryPage(navController: NavController, back: () -> Unit) {
    val ctx = LocalContext.current
    ImmersivePage(title = stringResource(R.string.settings_section_library), onBack = back) {
        immersiveGroup("library") {
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_release_notify),
                    checked = com.music.spotui.data.NewReleaseNotifier.on,
                    onChecked = { com.music.spotui.data.NewReleaseNotifier.setOn(ctx, it) },
                    detail = stringResource(R.string.settings_release_notify_detail),
                )
            }
            // Live Radio: adds the pinned Library row under Local Files (see com.music.spotui.radio).
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.live_radio_settings_title),
                    checked = com.music.spotui.radio.RadioFeaturePref.on,
                    onChecked = { com.music.spotui.radio.RadioFeaturePref.set(ctx, it) },
                    detail = stringResource(R.string.live_radio_settings_detail),
                )
            }
            // Songs marked "Not interested": skipped by lists, listed here to be shown again.
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.hidden_songs_title), detail = stringResource(R.string.hidden_songs_detail),
                    chevron = true, onClick = { navController.navigate(Routes.HiddenSongs.route) },
                )
            }
        }
        // Podcasts: SponsorBlock (SponsorBlockGroup.kt).
        sponsorBlockGroup()
    }
}

/** Lyrics: their sources, word by word or by line, the screen kept on, romanization and translation. */
@Composable
internal fun LyricsPage(open: (SettingsPage) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    var wordSync by remember { mutableStateOf(com.music.spotui.data.preferences.isLyricsWordSync(ctx)) }
    var lyricsExtra by remember { mutableStateOf(com.music.spotui.data.preferences.isLyricsExtraSources(ctx)) }
    ImmersivePage(title = stringResource(R.string.settings_section_lyrics), onBack = back) {
        immersiveGroup("lyrics") {
            row { com.music.spotui.ui.components.LyricsAppearanceControls() }
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_lyrics_blur_title),
                    checked = com.music.spotui.data.preferences.LyricsBlurPref.on,
                    onChecked = { com.music.spotui.data.preferences.LyricsBlurPref.set(ctx, it) },
                    detail = stringResource(R.string.settings_lyrics_blur_detail),
                )
            }
            // Lyrics: word by word (karaoke) first, or line by line with Spotify's first.
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.lyrics_word_sync_title), checked = wordSync,
                    onChecked = {
                        wordSync = it
                        com.music.spotui.data.preferences.setLyricsWordSync(ctx, it)
                        com.music.spotui.data.api.LyricsApi.wordSync = it
                        com.music.spotui.data.api.LyricsApi.forgetAll()
                    },
                    detail = stringResource(if (wordSync) R.string.lyrics_word_sync_on else R.string.lyrics_word_sync_off),
                )
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_player_lyrics_card_title), checked = com.music.spotui.data.preferences.PlayerLyricsCardPref.on,
                    onChecked = { com.music.spotui.data.preferences.PlayerLyricsCardPref.set(ctx, it) }, detail = stringResource(R.string.settings_player_lyrics_card_detail))
            }
            if (com.music.spotui.data.preferences.LookPref.look == com.music.spotui.data.preferences.Look.IMMERSIVE && com.music.spotui.data.preferences.PlayerLyricsCardPref.on) {
                row {
                    val previewLines = com.music.spotui.data.preferences.PlayerLyricsPreviewLinesPref.lines
                    val valueRes = when (previewLines) {
                        2 -> R.string.settings_player_lyrics_lines_2
                        3 -> R.string.settings_player_lyrics_lines_3
                        else -> R.string.settings_player_lyrics_lines_1
                    }
                    ImmersiveGroupRow(
                        title = stringResource(R.string.settings_player_lyrics_two_lines_title),
                        detail = stringResource(R.string.settings_player_lyrics_two_lines_detail),
                        value = stringResource(valueRes),
                        onClick = {
                            val next = if (previewLines >= 3) 1 else previewLines + 1
                            com.music.spotui.data.preferences.PlayerLyricsPreviewLinesPref.set(ctx, next)
                        },
                    )
                }
            }
            // NetEase and Genius after Spotify and LRCLIB (also in the lyrics' own menu).
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.lyrics_extra_title), checked = lyricsExtra,
                    onChecked = {
                        lyricsExtra = it
                        com.music.spotui.data.preferences.setLyricsExtraSources(ctx, it)
                        com.music.spotui.data.api.LyricsApi.extraSources = it
                        com.music.spotui.data.api.LyricsApi.extraSourcesOff = !it
                        com.music.spotui.data.api.LyricsApi.forgetAll()
                    },
                    detail = stringResource(R.string.lyrics_extra_summary),
                )
            }
            // Genius: the meaning of songs and the notes on their lines, and its lyrics as a last resort.
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_genius_title),
                    checked = com.music.spotui.data.preferences.GeniusPref.on,
                    onChecked = { com.music.spotui.data.preferences.GeniusPref.set(ctx, it) },
                    detail = stringResource(R.string.settings_genius_detail),
                )
            }
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_lyrics_keep_awake_title),
                    checked = com.music.spotui.data.preferences.LyricsKeepAwakePref.on,
                    onChecked = { com.music.spotui.data.preferences.LyricsKeepAwakePref.set(ctx, it) },
                    detail = stringResource(R.string.settings_lyrics_keep_awake_detail),
                )
            }
            // The song in Latin letters under its lines, when the lyrics carry one (as in the lyrics' menu).
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.lyrics_romanization),
                    checked = com.music.spotui.data.preferences.LyricsRomanizationPref.on,
                    onChecked = { com.music.spotui.data.preferences.LyricsRomanizationPref.set(ctx, it) },
                    detail = stringResource(R.string.settings_lyrics_romanization_detail),
                )
            }
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.lyrics_show_translate_button), checked = com.music.spotui.data.preferences.LyricsTranslateButtonPref.on,
                    onChecked = { com.music.spotui.data.preferences.LyricsTranslateButtonPref.set(ctx, it) }, detail = stringResource(R.string.lyrics_button_detail),
                )
            }
            row {
                val translateTo = com.music.spotui.data.preferences.getLyricTranslateLang(ctx)
                ImmersiveGroupRow(
                    stringResource(R.string.lyrics_translation_title), detail = stringResource(R.string.lyrics_translation_detail),
                    value = if (translateTo.isEmpty()) stringResource(R.string.language_auto)
                    else com.music.spotui.data.AppLanguage.nativeName(translateTo),
                    chevron = true, onClick = { open(SettingsPage.LyricsLanguage) },
                )
            }
        }
    }
}

@Composable
private fun StreamingPage(cellular: Boolean, back: () -> Unit) {
    val ctx = LocalContext.current
    var current by remember(cellular) { mutableStateOf(getStreamingQuality(ctx, cellular)) }
    // Very high is the Web Player's Premium level: offered with a Premium account, kept while chosen.
    val premium by app.myspoti.spotify.AccountPlan.premium.collectAsState()
    val choices = StreamingChoices.filter { it.first != StreamingQuality.VERY_HIGH || premium == true || current == StreamingQuality.VERY_HIGH }
    ImmersivePage(
        title = stringResource(if (cellular) R.string.quality_streaming_cell_title else R.string.quality_streaming_wifi_title),
        onBack = back,
    ) {
        immersiveGroup("choices", footerRes = R.string.quality_streaming_detail) {
            choices.forEach { (value, label, detail) ->
                row {
                    ImmersiveChoiceRow(stringResource(label), selected = current == value, detail = stringResource(detail),
                        onClick = { current = value; setStreamingQuality(ctx, value, cellular) })
                }
            }
        }
    }
}

@Composable
private fun NormalizeVolumePage(level: VolumeLevel?, back: () -> Unit, onSelect: (VolumeLevel?) -> Unit) {
    ImmersivePage(title = stringResource(R.string.settings_normalize_volume_title), onBack = back) {
        immersiveGroup("mode", footerRes = R.string.settings_normalize_volume_detail) {
            for ((choice, label) in normalizeVolumeChoices) {
                row {
                    ImmersiveChoiceRow(stringResource(label), selected = level == choice, onClick = { onSelect(choice) })
                }
            }
        }
    }
}

/** Transitions: off, a crossfade of a chosen length, or AutoMix with its options. */
@Composable
private fun CrossfadePage(back: () -> Unit) {
    val ctx = LocalContext.current
    val transition = com.music.spotui.data.preferences.TransitionPref
    val automix = com.music.spotui.automix.AutoMix
    val mode = transition.mode
    val scope = rememberCoroutineScope()
    var intro by remember { mutableStateOf(false) }
    // Why the song playing will not mix into the next one, while that is so.
    val reason = if (mode == TransitionMode.AUTOMIX) com.music.spotui.ui.components.autoMixReasonText(automix.whyNot()) else null
    var cacheRefresh by remember { mutableStateOf(0) }
    val cacheBytes by androidx.compose.runtime.produceState<Long?>(null, cacheRefresh) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { automix.cacheBytes() }
    }
    ImmersivePage(title = stringResource(R.string.settings_transitions_title), onBack = back) {
        immersiveGroup("mode", footerRes = R.string.settings_transitions_detail) {
            for ((m, title, detail) in listOf(
                Triple(TransitionMode.OFF, R.string.settings_crossfade_off, R.string.settings_transition_off_detail),
                Triple(TransitionMode.CROSSFADE, R.string.settings_crossfade_title, R.string.settings_transition_crossfade_detail),
                Triple(TransitionMode.AUTOMIX, R.string.settings_automix_title, R.string.settings_transition_automix_detail),
            )) {
                row {
                    ImmersiveChoiceRow(stringResource(title), selected = mode == m, detail = stringResource(detail),
                        onClick = {
                            transition.set(ctx, m)
                            if (m == TransitionMode.AUTOMIX && !com.music.spotui.ui.components.AutoMixIntro.seen) intro = true
                        })
                }
            }
        }
        if (reason != null) immersiveGroup("automix-now") {
            row { ImmersiveGroupRow(stringResource(reason)) }
        }
        if (mode == TransitionMode.CROSSFADE) immersiveGroup("length", headerRes = R.string.settings_crossfade_length, footerRes = R.string.settings_crossfade_detail) {
            // Any length from 1 to 12 s on a slider (it was four fixed choices).
            row {
                com.music.spotui.ui.components.CrossfadeSlider(Immersive.Accent, Immersive.Text, Immersive.TextSecondary,
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            }
        }
        // AutoMix, in the order its engine decides: how the songs are joined, how long and how far
        // the tempo may move, what Next does, then the musical options, the analysis and what is shown.
        if (mode == TransitionMode.AUTOMIX) immersiveGroup("automix-style", headerRes = R.string.settings_automix_style, footerRes = R.string.settings_automix_style_detail) {
            listOf(R.string.settings_automix_style_blend, R.string.settings_automix_style_cut, R.string.settings_automix_style_fade).forEachIndexed { i, label ->
                row { ImmersiveChoiceRow(stringResource(label), selected = automix.style == i, onClick = { automix.changeStyle(i) }) }
            }
            // The data-plan transitions are the blend's own engine: shown only with it.
            if (automix.style == 0) row {
                ImmersiveSwitchRow(stringResource(R.string.settings_automix_segue), checked = automix.segue,
                    onChecked = automix::changeSegue, detail = stringResource(R.string.settings_automix_segue_detail))
            }
        }
        if (mode == TransitionMode.AUTOMIX) immersiveGroup("automix-length", headerRes = R.string.settings_automix_length, footerRes = R.string.settings_automix_length_detail) {
            listOf(R.string.settings_automix_length_short, R.string.settings_automix_length_auto, R.string.settings_automix_length_long).forEachIndexed { i, label ->
                row { ImmersiveChoiceRow(stringResource(label), selected = automix.mixLength == i, onClick = { automix.changeMixLength(i) }) }
            }
            row { DurationStepper(R.string.settings_automix_duration_min, automix.minDurationSeconds, zero = R.string.settings_automix_duration_auto) { v ->
                automix.changeDurationBounds(v, if (automix.maxDurationSeconds in 1 until v) v else automix.maxDurationSeconds)
            } }
            row { DurationStepper(R.string.settings_automix_duration_max, automix.maxDurationSeconds, zero = R.string.settings_automix_duration_none) { v ->
                automix.changeDurationBounds(if (v in 1 until automix.minDurationSeconds) v else automix.minDurationSeconds, v)
            } }
        }
        if (mode == TransitionMode.AUTOMIX) immersiveGroup("automix-tempo", headerRes = R.string.settings_automix_tempo, footerRes = R.string.settings_automix_tempo_detail) {
            listOf(R.string.settings_automix_tempo_strict, R.string.settings_automix_tempo_normal, R.string.settings_automix_tempo_wide).forEachIndexed { i, label ->
                row { ImmersiveChoiceRow(stringResource(label), selected = automix.tempoRange == i, onClick = { automix.changeTempoRange(i) }) }
            }
        }
        if (mode == TransitionMode.AUTOMIX) immersiveGroup("automix-next", headerRes = R.string.settings_automix_on_next, footerRes = R.string.settings_automix_on_next_detail) {
            listOf(R.string.settings_automix_next_cut, R.string.settings_automix_next_quick, R.string.settings_automix_next_full).forEachIndexed { i, label ->
                row { ImmersiveChoiceRow(stringResource(label), selected = automix.nextStyle == i, onClick = { automix.changeNextStyle(i) }) }
            }
        }
        if (mode == TransitionMode.AUTOMIX) immersiveGroup("automix", headerRes = R.string.settings_automix_options, footerRes = R.string.settings_automix_detail) {
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_automix_harmonic), checked = automix.harmonic,
                    onChecked = automix::changeHarmonic, detail = stringResource(R.string.settings_automix_harmonic_detail))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_automix_eq), checked = automix.djEq,
                    onChecked = automix::changeDjEq, detail = stringResource(R.string.settings_automix_eq_detail))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_automix_album_order), checked = automix.albumOrder,
                    onChecked = automix::changeAlbumOrder, detail = stringResource(R.string.settings_automix_album_order_detail))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_automix_podcasts), checked = automix.mixPodcasts,
                    onChecked = automix::changeMixPodcasts, detail = stringResource(R.string.settings_automix_podcasts_detail))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_automix_orpheon), checked = automix.orpheon,
                    onChecked = automix::changeOrpheon, detail = stringResource(R.string.settings_automix_orpheon_detail))
            }
            // The session DJ steers the older planner only: the data-plan transitions decide on their own.
            if (!automix.segueActive) row {
                ImmersiveSwitchRow(stringResource(R.string.settings_automix_session), checked = automix.sessionDj,
                    onChecked = automix::changeSessionDj, detail = stringResource(R.string.settings_automix_session_detail))
            }
        }
        if (mode == TransitionMode.AUTOMIX) immersiveGroup("automix-analysis", headerRes = R.string.settings_automix_analysis) {
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_automix_mobile_data), checked = automix.analyzeOnMobileData,
                    onChecked = automix::changeAnalyzeOnMobileData, detail = stringResource(R.string.settings_automix_mobile_data_detail))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_automix_performance), checked = automix.performancePriority,
                    onChecked = automix::changePerformancePriority, detail = stringResource(R.string.settings_automix_performance_detail))
            }
        }
        if (mode == TransitionMode.AUTOMIX) immersiveGroup("automix-display", headerRes = R.string.settings_automix_display) {
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_automix_show), checked = automix.showInPlayer,
                    onChecked = automix::changeShowInPlayer, detail = stringResource(R.string.settings_automix_show_detail))
            }
            if (automix.showInPlayer) listOf(R.string.settings_crossfade_off, R.string.settings_automix_pulse_subtle, R.string.settings_automix_pulse_strong).forEachIndexed { i, label ->
                row { ImmersiveChoiceRow(stringResource(R.string.settings_automix_pulse) + " · " + stringResource(label), selected = automix.pulseLevel == i, onClick = { automix.changePulseLevel(i) }) }
            }
        }
        // The analyses kept on the phone: dropped, the songs are analysed again when they play.
        if (mode == TransitionMode.AUTOMIX) immersiveGroup("automix-cache") {
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.settings_automix_cache),
                    detail = cacheBytes?.let { stringResource(R.string.settings_automix_cache_detail, android.text.format.Formatter.formatShortFileSize(ctx, it)) },
                    trailing = {
                        TextButton(enabled = (cacheBytes ?: 0L) > 0L, onClick = {
                            scope.launch {
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { automix.clearCache() }
                                cacheRefresh++
                            }
                        }) { Text(stringResource(R.string.settings_automix_cache_clear), color = if ((cacheBytes ?: 0L) > 0L) Immersive.Accent else Immersive.TextSecondary) }
                    },
                )
            }
        }
    }
    if (intro) ImmersiveAlertDialog(
        onDismissRequest = { intro = false; com.music.spotui.ui.components.AutoMixIntro.markSeen() },
        title = { Text(stringResource(R.string.settings_automix_intro_title), style = Immersive.Headline) },
        text = { Text(stringResource(R.string.settings_automix_intro_text), style = Immersive.Subhead) },
        confirmButton = {
            TextButton(onClick = { intro = false; com.music.spotui.ui.components.AutoMixIntro.markSeen() }) {
                Text(stringResource(R.string.settings_automix_intro_ok), color = Immersive.Accent)
            }
        },
    )
}

// ---------------------------------------------------------------- Downloads

@Composable
private fun DownloadsPage(navController: NavController, open: (SettingsPage) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val quality = getDownloadQuality(ctx)
    val size =android.text.format.Formatter.formatShortFileSize(ctx, com.music.spotui.data.offline.OfflineStore.totalBytes())
    // The first extension of the download order, when it announces settings here; its role quality
    // takes the place of the app's (kept, and still passed to every extension as `quality`).
    val registry by com.music.spotui.extensions.Extensions.registry.collectAsStateWithLifecycle()
    val ext = remember(registry) { com.music.spotui.extensions.Extensions.sectionPlacement(app.myspoti.extensions.SettingSection.DOWNLOADS) }
    val extHeader = ext?.let { stringResource(R.string.ext_section_settings, it.name) }
    ImmersivePage(title = stringResource(R.string.settings_section_downloads), onBack = back) {
        if (ext?.hidesAppQuality != true) immersiveGroup("quality", footerRes = R.string.quality_download_detail) {
            row {
                ImmersiveGroupRow(stringResource(R.string.quality_download_title),
                    value = stringResource(DownloadChoices.first { it.first == quality }.second) + " · " +
                        stringResource(if (com.music.spotui.data.preferences.getDownloadQualityMode(ctx) == com.music.spotui.data.preferences.DownloadQualityMode.REQUIRE) R.string.download_quality_require else R.string.download_quality_prefer), chevron = true,
                    onClick = { open(SettingsPage.DownloadQuality) })
            }
        }
        if (ext != null && extHeader != null) extensionSectionGroup(ext, extHeader)
        // Where downloads come from: the download-source extensions, in the order they are asked.
        sourcesLink(app.myspoti.extensions.Action.DOWNLOAD_SOURCE, open)
        if (com.music.spotui.extensions.Extensions.sources(app.myspoti.extensions.Action.DOWNLOAD_SOURCE).isEmpty()) immersiveGroup("source") {
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.downloads_source_row_title),
                    detail = stringResource(
                        if (com.music.spotui.extensions.Extensions.hasDownloadSource()) R.string.downloads_source_row_on
                        else R.string.downloads_source_row_off,
                    ),
                    chevron = true, onClick = { navController.navigate(Routes.Extensions.route) },
                )
            }
        }
        // A downloaded song's lyrics kept with it, shown without a connection.
        immersiveGroup("lyrics") {
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_download_lyrics_title), checked = com.music.spotui.data.preferences.LyricsOfflinePref.on,
                    onChecked = { com.music.spotui.data.preferences.LyricsOfflinePref.set(ctx, it) }, detail = stringResource(R.string.settings_download_lyrics_detail))
            }
        }
        // Songs as plain files in the phone's Download folder, visible in the file manager.
        immersiveGroup("visible") {
            row {
                val public = com.music.spotui.data.preferences.isPublicDownloads(ctx)
                val granted = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R &&
                    android.os.Environment.isExternalStorageManager()
                ImmersiveSwitchRow(stringResource(R.string.settings_download_public_title), checked = public,
                    onChecked = {
                        com.music.spotui.data.preferences.setPublicDownloads(ctx, it)
                        com.music.spotui.data.offline.OfflineStore.refreshPublicMode(ctx)
                        // All files access exists only on Android 11+: on older phones the
                        // toggle simply stays without effect (the store falls back to private).
                        if (it && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R && !granted) {
                            ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                data = android.net.Uri.fromParts("package", ctx.packageName, null)
                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            })
                        }
                    },
                    detail = stringResource(if (public && !granted) R.string.settings_download_public_needs_access else R.string.settings_download_public_detail))
            }
        }
        // Their space and their removal: in Storage.
        if (com.music.spotui.data.offline.OfflineStore.tracks.isNotEmpty()) immersiveGroup("storage") {
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.settings_section_storage), detail = stringResource(R.string.downloads_size, size),
                    chevron = true, onClick = { open(SettingsPage.Storage) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Storage

/** What the app keeps on the phone: the media cache's size, the caches (emptied here) and the downloads. */
@Composable
internal fun StoragePage(back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val storage = com.music.spotui.data.AppStorage
    var ask by remember { mutableStateOf(false) }
    var refresh by remember { mutableStateOf(0) }
    var clearing by remember { mutableStateOf(false) }
    val usage by androidx.compose.runtime.produceState<com.music.spotui.data.AppStorage.Usage?>(null, refresh) { value = storage.usage(ctx) }
    val size = android.text.format.Formatter.formatShortFileSize(ctx, com.music.spotui.data.offline.OfflineStore.totalBytes())
    val opened = storage.mediaCacheMbOpen
    val labels = storage.MEDIA_CACHE_CHOICES.associateWith { com.music.spotui.ui.screens.cacheSizeLabel(it) }
    ImmersivePage(title = stringResource(R.string.settings_section_storage), onBack = back) {
        immersiveGroup("media", headerRes = R.string.settings_storage_media_cache,
            footerRes = if (opened != null && opened != storage.mediaCacheMb) R.string.settings_storage_media_cache_restart else R.string.settings_storage_media_cache_detail) {
            storage.MEDIA_CACHE_CHOICES.forEach { mb ->
                row { ImmersiveChoiceRow(labels.getValue(mb), selected = storage.mediaCacheMb == mb, onClick = { storage.chooseMediaCacheMb(mb) }) }
            }
        }
        immersiveGroup("caches") {
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_storage_clear_on_start),
                    checked = storage.clearMediaOnNewSession,
                    onChecked = storage::chooseClearMediaOnNewSession,
                    detail = stringResource(R.string.settings_storage_clear_on_start_detail),
                )
            }
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.settings_storage_clear_cache),
                    detail = usage?.let { stringResource(R.string.settings_storage_clear_cache_detail, android.text.format.Formatter.formatShortFileSize(ctx, it.caches)) },
                    enabled = !clearing,
                    onClick = {
                        clearing = true
                        scope.launch {
                            storage.clearCaches(ctx)
                            clearing = false
                            refresh++
                            android.widget.Toast.makeText(ctx, ctx.getString(R.string.settings_storage_cleared), android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }
        if (com.music.spotui.data.offline.OfflineStore.tracks.isNotEmpty()) immersiveGroup("remove") {
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.settings_item_remove_downloads_title), detail = stringResource(R.string.downloads_size, size),
                    destructive = true, onClick = { ask = true },
                )
            }
        }
    }
    if (ask) ImmersiveAlertDialog(
        onDismissRequest = { ask = false },
        title = { Text(stringResource(R.string.settings_storage_remove_downloads_dialog_title), style = Immersive.Headline) },
        text = { Text(stringResource(R.string.playlist_entity_remove_download_dialog_description), style = Immersive.Subhead) },
        confirmButton = {
            TextButton(onClick = { ask = false; com.music.spotui.data.offline.OfflineDownloader.removeAll() }) {
                Text(stringResource(R.string.playlist_entity_remove_download_dialog_positive_button), color = Immersive.Destructive)
            }
        },
        dismissButton = {
            TextButton(onClick = { ask = false }) { Text(stringResource(R.string.add_to_playlist_button_cancel), color = Immersive.Accent) }
        },
    )
}

@Composable
private fun DownloadQualityPage(back: () -> Unit) {
    val ctx = LocalContext.current
    var current by remember { mutableStateOf(getDownloadQuality(ctx)) }
    ImmersivePage(title = stringResource(R.string.quality_download_title), onBack = back) {
        immersiveGroup("choices", footerRes = R.string.quality_download_detail) {
            DownloadChoices.forEach { (value, label, detail) ->
                row {
                    ImmersiveChoiceRow(stringResource(label), selected = current == value, detail = stringResource(detail),
                        onClick = { current = value; setDownloadQuality(ctx, value) })
                }
            }
        }
        item(key = "quality-mode") { com.music.spotui.ui.components.DownloadQualityModePicker() }
    }
}

// ---------------------------------------------------------------- Data and battery

@Composable
private fun DataPage(back: () -> Unit) {
    val ctx = LocalContext.current
    val energy by app.myspoti.power.EnergySettings.state.collectAsStateWithLifecycle()
    // Battery optimization off = music and Connect keep going with the screen off.
    var exempt by remember { mutableStateOf(app.myspoti.power.BatteryExemption.isExempt(ctx)) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        exempt = app.myspoti.power.BatteryExemption.isExempt(ctx)
    }
    ImmersivePage(title = stringResource(R.string.settings_section_data), onBack = back) {
        immersiveGroup("data") {
            row {
                ImmersiveSwitchRow(stringResource(R.string.energy_saver_title), checked = energy.manualSaver,
                    onChecked = app.myspoti.power.EnergySettings::setSaver, detail = stringResource(R.string.energy_saver_summary))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.smooth_display_title), checked = energy.smoothDisplay,
                    onChecked = app.myspoti.power.EnergySettings::setSmoothDisplay, detail = stringResource(R.string.smooth_display_summary))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.thermal_guard_title), checked = energy.thermalGuard,
                    onChecked = app.myspoti.power.EnergySettings::setThermalGuard,
                    detail = stringResource(if (energy.policy.thermalLimited) R.string.thermal_guard_active else R.string.thermal_guard_summary))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.data_saver_title), checked = com.music.spotui.data.DataSaver.enabled,
                    onChecked = com.music.spotui.data.DataSaver::set, detail = stringResource(R.string.data_saver_summary))
            }
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.background_playback_title), checked = exempt,
                    onChecked = {
                        if (exempt) ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        else app.myspoti.power.BatteryExemption.request(ctx)
                    },
                    detail = stringResource(if (exempt) R.string.background_playback_on else R.string.background_playback_off),
                )
            }
            // Samsung's "Sleeping apps" is a second list: the app has to be in Never sleeping apps too.
            if (app.myspoti.power.BatteryExemption.isSamsung()) row {
                ImmersiveGroupRow(
                    stringResource(R.string.background_playback_open), detail = stringResource(R.string.background_playback_samsung),
                    chevron = true, onClick = { app.myspoti.power.BatteryExemption.openAppSettings(ctx) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Display

@Composable
private fun DisplayPage(open: (SettingsPage) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    var canvasWifiOnly by remember { mutableStateOf(com.music.spotui.data.preferences.isCanvasWifiOnly(ctx)) }
    val energy by app.myspoti.power.EnergySettings.state.collectAsStateWithLifecycle()
    val look = com.music.spotui.data.preferences.LookPref.look
    val rotation = com.music.spotui.data.preferences.OrientationPref.mode
    val language = remember { com.music.spotui.data.AppLanguage.current(ctx) }
    val auto = stringResource(R.string.language_auto)
    ImmersivePage(title = stringResource(R.string.settings_section_display), onBack = back) {
        immersiveGroup("look") {
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.settings_look_title),
                    value = stringResource(if (look == com.music.spotui.data.preferences.Look.CLASSIC) R.string.look_classic else R.string.look_immersive),
                    chevron = true, onClick = { open(SettingsPage.Look) },
                )
            }
            row { AccentRow(com.music.spotui.data.preferences.Look.IMMERSIVE) }
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.wallpaper_title),
                    detail = stringResource(R.string.wallpaper_detail),
                    value = com.music.spotui.ui.components.wallpaperValue(),
                    chevron = true, onClick = { open(SettingsPage.Wallpaper) },
                )
            }
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.themes_title),
                    detail = stringResource(R.string.themes_detail),
                    value = com.music.spotui.ui.components.themeValue(),
                    chevron = true, onClick = { open(SettingsPage.Themes) },
                )
            }
            row { com.music.spotui.ui.components.HeaderFontControls(Immersive.Text, Immersive.TextSecondary) }
            // Material You is the Classic look's: this look's colours come from the playing cover.
            if (look == com.music.spotui.data.preferences.Look.CLASSIC && com.music.spotui.data.preferences.DynamicColorPref.available) row {
                ImmersiveSwitchRow(stringResource(R.string.settings_dynamic_color_title), checked = com.music.spotui.data.preferences.DynamicColorPref.on,
                    onChecked = { com.music.spotui.data.preferences.DynamicColorPref.set(ctx, it) }, detail = stringResource(R.string.settings_dynamic_color_detail))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_system_font_title), checked = com.music.spotui.data.preferences.AppFontPref.system,
                    onChecked = { com.music.spotui.data.preferences.AppFontPref.set(ctx, it) }, detail = stringResource(R.string.settings_system_font_detail))
            }
        }
        immersiveGroup("display") {
            if (look == com.music.spotui.data.preferences.Look.IMMERSIVE) row {
                val glass = com.music.spotui.ui.immersive.shell.liquidGlassAvailability()
                val unsupported = glass == com.music.spotui.ui.immersive.shell.LiquidGlassAvailability.UNSUPPORTED
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_liquid_glass_title),
                    checked = com.music.spotui.data.preferences.LiquidGlassPref.on && !unsupported,
                    enabled = !unsupported,
                    onChecked = { com.music.spotui.data.preferences.LiquidGlassPref.set(ctx, it) },
                    detail = stringResource(
                        when (glass) {
                            com.music.spotui.ui.immersive.shell.LiquidGlassAvailability.UNSUPPORTED -> R.string.settings_liquid_glass_unsupported
                            com.music.spotui.ui.immersive.shell.LiquidGlassAvailability.REDUCED -> R.string.settings_liquid_glass_reduced
                            com.music.spotui.ui.immersive.shell.LiquidGlassAvailability.AVAILABLE -> R.string.settings_liquid_glass_detail
                        },
                    ),
                )
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_amoled_theme), checked = energy.blackPreference,
                    onChecked = app.myspoti.power.EnergySettings::setBlackBackground, detail = stringResource(R.string.settings_amoled_theme_subtitle))
            }
            // The looping visuals, as in the Classic settings: off while the energy saver holds them.
            if (look == com.music.spotui.data.preferences.Look.IMMERSIVE) {
                row { ImmersiveSwitchRow(stringResource(R.string.chrome_handle), checked = com.music.spotui.data.preferences.ImmersiveChromePref.handle, onChecked = { com.music.spotui.data.preferences.ImmersiveChromePref.handle(it) }, detail = stringResource(R.string.chrome_handle_detail)) }
                row { ImmersiveSwitchRow(stringResource(R.string.chrome_stats), checked = com.music.spotui.data.preferences.ImmersiveChromePref.stats, onChecked = { com.music.spotui.data.preferences.ImmersiveChromePref.stats(it) }, detail = stringResource(R.string.chrome_stats_detail)) }
                row { ImmersiveSwitchRow(stringResource(R.string.chrome_canvas), checked = com.music.spotui.data.preferences.ImmersiveChromePref.canvas, onChecked = { com.music.spotui.data.preferences.ImmersiveChromePref.canvas(it) }, detail = stringResource(R.string.chrome_canvas_detail)) }
                row {
                    androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        val coverSize = com.music.spotui.data.preferences.ImmersivePlayerCoverPref.size
                        Text(stringResource(R.string.player_cover_size), style = Immersive.Body, color = Immersive.Text)
                        Text(stringResource(R.string.player_cover_size_detail), style = Immersive.Caption, color = Immersive.TextSecondary)
                        androidx.compose.material3.Slider(
                            value = coverSize,
                            onValueChange = { com.music.spotui.data.preferences.ImmersivePlayerCoverPref.previewSize(it) },
                            onValueChangeFinished = { com.music.spotui.data.preferences.ImmersivePlayerCoverPref.saveSize(ctx) },
                            enabled = !com.music.spotui.data.preferences.ImmersivePlayerCoverPref.fullScreen,
                            modifier = Modifier.semantics { contentDescription = ctx.getString(R.string.player_cover_size) },
                            colors = androidx.compose.material3.SliderDefaults.colors(
                                thumbColor = Immersive.Accent, activeTrackColor = Immersive.Accent,
                            ),
                        )
                    }
                }
                row {
                    ImmersiveSwitchRow(
                        stringResource(R.string.player_cover_fullscreen),
                        checked = com.music.spotui.data.preferences.ImmersivePlayerCoverPref.fullScreen,
                        onChecked = { com.music.spotui.data.preferences.ImmersivePlayerCoverPref.setFullScreen(ctx, it) },
                        detail = stringResource(R.string.player_cover_fullscreen_detail),
                    )
                }
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_item_canvas_title),
                    checked = energy.canvasEnabled && !energy.policy.saverEnabled,
                    enabled = !energy.policy.saverEnabled,
                    onChecked = app.myspoti.power.EnergySettings::setCanvasEnabled,
                    detail = stringResource(if (energy.policy.saverEnabled) R.string.energy_saver_summary else R.string.video_settings_canvas_subtitle))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.canvas_wifi_only), checked = canvasWifiOnly,
                    onChecked = { canvasWifiOnly = it; com.music.spotui.data.preferences.setCanvasWifiOnly(ctx, it) },
                    detail = stringResource(R.string.canvas_wifi_only_detail))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_music_video_title), checked = com.music.spotui.data.preferences.MusicVideoPref.on,
                    onChecked = { com.music.spotui.data.preferences.MusicVideoPref.set(ctx, it) }, detail = stringResource(R.string.settings_music_video_detail))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_song_pip_title), checked = com.music.spotui.data.preferences.SongPipPref.on,
                    onChecked = { com.music.spotui.data.preferences.SongPipPref.set(ctx, it) }, detail = stringResource(R.string.settings_song_pip_detail))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_hide_dj_title), checked = com.music.spotui.data.preferences.HideDjPref.on,
                    onChecked = { com.music.spotui.data.preferences.HideDjPref.set(ctx, it) }, detail = stringResource(R.string.settings_hide_dj_detail))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_hide_podcasts_title), checked = com.music.spotui.data.preferences.HidePodcastsPref.on,
                    onChecked = { com.music.spotui.data.preferences.HidePodcastsPref.set(ctx, it) }, detail = stringResource(R.string.settings_hide_podcasts_detail))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_hide_audiobooks_title), checked = com.music.spotui.data.preferences.HideAudiobooksPref.on,
                    onChecked = { com.music.spotui.data.preferences.HideAudiobooksPref.set(ctx, it) }, detail = stringResource(R.string.settings_hide_audiobooks_detail))
            }

            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_player_source_title), checked = com.music.spotui.data.preferences.PlayerSourceLinePref.on,
                    onChecked = { com.music.spotui.data.preferences.PlayerSourceLinePref.set(ctx, it) }, detail = stringResource(R.string.settings_player_source_detail))
            }
            row {
                ImmersiveSwitchRow(stringResource(R.string.artwork_loop_title), checked = com.music.spotui.data.preferences.ArtworkLoopPref.on,
                    onChecked = { com.music.spotui.data.preferences.ArtworkLoopPref.set(ctx, it) }, detail = stringResource(R.string.artwork_loop_detail))
            }
            if (look == com.music.spotui.data.preferences.Look.IMMERSIVE) {
                row {
                    ImmersiveSwitchRow(stringResource(R.string.settings_player_capsule_title), checked = com.music.spotui.data.preferences.PlayerCapsulePref.on,
                        onChecked = { com.music.spotui.data.preferences.PlayerCapsulePref.set(ctx, it) }, detail = stringResource(R.string.settings_player_capsule_detail))
                }
                row {
                    ImmersiveSwitchRow(stringResource(R.string.settings_player_modes_title), checked = com.music.spotui.data.preferences.PlayerModesPref.on,
                        onChecked = { com.music.spotui.data.preferences.PlayerModesPref.set(ctx, it) }, detail = stringResource(R.string.settings_player_modes_detail))
                }
                row {
                    ImmersiveSwitchRow(stringResource(R.string.settings_player_volume_title), checked = com.music.spotui.data.preferences.PlayerVolumePref.on,
                        onChecked = { com.music.spotui.data.preferences.PlayerVolumePref.set(ctx, it) }, detail = stringResource(R.string.settings_player_volume_detail))
                }
            }
        }
        immersiveGroup("layout") {
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.settings_rotation_title),
                    value = stringResource(rotationLabel(rotation)), chevron = true, onClick = { open(SettingsPage.Rotation) },
                )
            }
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.settings_item_app_language_title),
                    value = if (language == com.music.spotui.data.AppLanguage.SYSTEM) auto else com.music.spotui.data.AppLanguage.nativeName(language),
                    chevron = true, onClick = { open(SettingsPage.Language) },
                )
            }
        }
    }
}

private fun rotationLabel(mode: String): Int = when (mode) {
    com.music.spotui.data.preferences.OrientationPref.AUTO -> R.string.settings_rotation_auto
    com.music.spotui.data.preferences.OrientationPref.LANDSCAPE -> R.string.settings_rotation_landscape
    else -> R.string.settings_rotation_portrait
}

/** The accent colour of one look, for everyone (the same palette the supporter sheet uses). */
@Composable
private fun AccentRow(look: com.music.spotui.data.preferences.Look) {
    val ctx = LocalContext.current
    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(stringResource(R.string.supporter_accent), style = Immersive.Body)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 10.dp)) {
            for (a in com.music.spotui.data.api.SupportReminder.Accent.entries) {
                val selected = com.music.spotui.data.api.SupportReminder.accentOf(look) == a
                val name = stringResource(when (a) {
                    com.music.spotui.data.api.SupportReminder.Accent.GREEN -> R.string.color_green
                    com.music.spotui.data.api.SupportReminder.Accent.BLUE -> R.string.color_blue
                    com.music.spotui.data.api.SupportReminder.Accent.PURPLE -> R.string.color_purple
                    com.music.spotui.data.api.SupportReminder.Accent.PINK -> R.string.color_pink
                    com.music.spotui.data.api.SupportReminder.Accent.ORANGE -> R.string.color_orange
                })
                Box(
                    Modifier.size(38.dp)
                        .semantics { contentDescription = name; role = Role.RadioButton }
                        .clip(CircleShape).background(a.color)
                        .then(if (selected) Modifier.border(3.dp, Immersive.Text, CircleShape) else Modifier)
                        .clickable { com.music.spotui.data.api.SupportReminder.setAccent(ctx, look, a) },
                )
            }
        }
    }
}

@Composable
private fun WidgetsPage(back: () -> Unit) {
    val ctx = LocalContext.current
    ImmersivePage(title = stringResource(R.string.settings_section_widgets), onBack = back) {
        immersiveGroup("options") {
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_widget_quality_title),
                    checked = com.music.spotui.data.preferences.WidgetPrefs.showQuality,
                    onChecked = { com.music.spotui.data.preferences.WidgetPrefs.setShowQuality(ctx, it) },
                    detail = stringResource(R.string.settings_widget_quality_detail),
                )
            }
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_widget_lyrics_title),
                    checked = com.music.spotui.data.preferences.WidgetPrefs.showLyrics,
                    onChecked = { com.music.spotui.data.preferences.WidgetPrefs.setShowLyrics(ctx, it) },
                    detail = stringResource(R.string.settings_widget_lyrics_detail),
                )
            }
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_widget_swap_title),
                    checked = com.music.spotui.data.preferences.WidgetPrefs.swapDashboardSections,
                    onChecked = { com.music.spotui.data.preferences.WidgetPrefs.setSwapDashboardSections(ctx, it) },
                    detail = stringResource(R.string.settings_widget_swap_detail),
                )
            }
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_widget_cover_title),
                    checked = com.music.spotui.data.preferences.WidgetPrefs.showCover,
                    onChecked = { com.music.spotui.data.preferences.WidgetPrefs.setShowCover(ctx, it) },
                    detail = stringResource(R.string.settings_widget_cover_detail),
                )
            }
        }
        immersiveGroup("add") {
            for ((labelRes, detailRes, cls) in listOf(
                Triple(R.string.settings_widget_add_mini, R.string.widget_compact_description, com.music.spotui.widget.CompactPlayerWidget::class.java),
                Triple(R.string.settings_widget_add_bar, R.string.widget_quality_lyrics_description, com.music.spotui.widget.QualityLyricsWidget::class.java),
                Triple(R.string.settings_widget_add_dashboard, R.string.widget_dashboard_description, com.music.spotui.widget.DashboardWidget::class.java),
            )) {
                row {
                    ImmersiveGroupRow(
                        stringResource(labelRes),
                        detail = stringResource(detailRes),
                        onClick = {
                            if (!com.music.spotui.widget.MusicWidgetHub.requestPin(ctx, cls)) {
                                android.widget.Toast.makeText(ctx, ctx.getString(R.string.settings_widget_pin_unsupported), android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }
        }
        immersiveGroup("actions") {
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.settings_widget_refresh_title),
                    icon = Icons.Rounded.Refresh,
                    detail = stringResource(R.string.settings_widget_refresh_detail),
                    onClick = {
                        com.music.spotui.widget.MusicWidgetHub.forceRefresh(ctx)
                        android.widget.Toast.makeText(ctx, ctx.getString(R.string.settings_widget_refreshed), android.widget.Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
    }
}

@Composable
private fun LookPage(back: () -> Unit) {
    val ctx = LocalContext.current
    val current = com.music.spotui.data.preferences.LookPref.look
    ImmersivePage(title = stringResource(R.string.settings_look_title), onBack = back) {
        immersiveGroup("choices") {
            for (l in com.music.spotui.data.preferences.Look.entries) {
                val classic = l == com.music.spotui.data.preferences.Look.CLASSIC
                row {
                    ImmersiveChoiceRow(
                        stringResource(if (classic) R.string.look_classic else R.string.look_immersive),
                        selected = current == l,
                        detail = stringResource(if (classic) R.string.look_classic_detail else R.string.look_immersive_detail),
                        onClick = { com.music.spotui.data.preferences.LookPref.set(ctx, l) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RotationPage(back: () -> Unit) {
    val ctx = LocalContext.current
    val pref = com.music.spotui.data.preferences.OrientationPref
    ImmersivePage(title = stringResource(R.string.settings_rotation_title), onBack = back) {
        immersiveGroup("choices") {
            for ((value, label) in listOf(
                pref.PORTRAIT to R.string.settings_rotation_portrait,
                pref.AUTO to R.string.settings_rotation_auto,
                pref.LANDSCAPE to R.string.settings_rotation_landscape,
            )) {
                row { ImmersiveChoiceRow(stringResource(label), selected = pref.mode == value, onClick = { pref.set(ctx, value) }) }
            }
        }
    }
}

/** "App language": Automatic (French or English) or any language with Spotify's labels. */
@Composable
private fun LanguagePage(back: () -> Unit) {
    val ctx = LocalContext.current
    val current = remember { com.music.spotui.data.AppLanguage.current(ctx) }
    val auto = stringResource(R.string.language_auto)
    fun label(tag: String) = if (tag == com.music.spotui.data.AppLanguage.SYSTEM) auto else com.music.spotui.data.AppLanguage.nativeName(tag)
    ImmersivePage(title = stringResource(R.string.settings_item_app_language_title), onBack = back) {
        immersiveGroup("choices", footerRes = R.string.language_partial_note) {
            com.music.spotui.data.AppLanguage.AVAILABLE.forEach { tag ->
                row {
                    ImmersiveChoiceRow(
                        label(tag), selected = tag == current,
                        detail = if (tag == com.music.spotui.data.AppLanguage.SYSTEM) stringResource(R.string.language_auto_detail) else null,
                        onClick = {
                            if (tag != current) {
                                com.music.spotui.data.AppLanguage.apply(ctx, tag)
                                // Screens take the new language when the activity is rebuilt.
                                generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }
                                    .filterIsInstance<android.app.Activity>().firstOrNull()?.recreate()
                            }
                        },
                    )
                }
            }
        }
    }
}

/** "Translation language" of the lyrics: the app's languages (as "App language"); Automatic is the phone's. */
@Composable
private fun LyricsLanguagePage(back: () -> Unit) {
    val ctx = LocalContext.current
    var current by remember { mutableStateOf(com.music.spotui.data.preferences.getLyricTranslateLang(ctx)) }
    val auto = stringResource(R.string.language_auto)
    fun label(tag: String) = if (tag == com.music.spotui.data.AppLanguage.SYSTEM) auto else com.music.spotui.data.AppLanguage.nativeName(tag)
    ImmersivePage(title = stringResource(R.string.lyrics_translation_title), onBack = back) {
        immersiveGroup("choices", footerRes = R.string.lyrics_translation_detail) {
            com.music.spotui.data.AppLanguage.AVAILABLE.forEach { tag ->
                row {
                    ImmersiveChoiceRow(label(tag), selected = tag == current,
                        onClick = { current = tag; com.music.spotui.data.preferences.setLyricTranslateLang(ctx, tag) })
                }
            }
        }
    }
}

// ---------------------------------------------------------------- App

@Composable
private fun AppPage(navController: NavController, back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val check = com.music.spotui.data.api.rememberUpdateCheckState(ctx)
    ImmersivePage(title = stringResource(R.string.settings_section_app), onBack = back) {
        immersiveGroup("updates") {
            row {
                ImmersiveSwitchRow(stringResource(R.string.settings_auto_update_title), checked = com.music.spotui.data.preferences.AutoUpdateCheckPref.on,
                    onChecked = { com.music.spotui.data.preferences.AutoUpdateCheckPref.set(ctx, it) }, detail = stringResource(R.string.settings_auto_update_detail))
            }
            row {
                val known = com.music.spotui.updateRelease.value ?: remember { com.music.spotui.data.api.UpdateChecker.known(ctx) }
                val detail = buildString {
                    if (known != null) appendLine(ctx.getString(R.string.settings_update_available, known.version))
                    check.message?.takeIf { known == null || check.isError }?.let { appendLine(it) }
                    append(check.lastCheckedText)
                }
                ImmersiveGroupRow(
                    stringResource(R.string.settings_about_version, app.myspoti.engine.BuildConfig.VERSION_NAME),
                    detail = detail,
                    detailColor = if (check.isError) Immersive.Destructive else Immersive.TextSecondary,
                    onClick = if (known != null) ({ com.music.spotui.updateRelease.value = known }) else null,
                    trailing = {
                        if (check.checking) androidx.compose.material3.CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Immersive.Accent)
                        else androidx.compose.material3.IconButton(onClick = { scope.launch { check.run() } }) {
                            androidx.compose.material3.Icon(Icons.Rounded.Refresh, stringResource(R.string.settings_update_refresh), tint = Immersive.Accent)
                        }
                    },
                )
            }
        }
        immersiveGroup("repair") {
            // The hidden Web Player stuck or crashed: rebuild it without leaving the app.
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.restart_player_title), detail = stringResource(R.string.restart_player_detail),
                    onClick = {
                        app.myspoti.host.android.MyspotiRuntime.host.reload()
                        android.widget.Toast.makeText(ctx, ctx.getString(R.string.restart_player_done), android.widget.Toast.LENGTH_SHORT).show()
                    },
                )
            }
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.diagnostic_export_title), detail = stringResource(R.string.diagnostic_export_detail),
                    onClick = {
                        val file = runCatching { app.myspoti.host.android.DiagnosticReport.export(ctx) }.getOrNull()
                        if (file != null) shareDiagnosticReport(ctx, file)
                        else android.widget.Toast.makeText(ctx, ctx.getString(R.string.diagnostic_export_failed), android.widget.Toast.LENGTH_SHORT).show()
                    },
                )
            }
            row {
                val ghCtx = androidx.compose.ui.platform.LocalContext.current
                Column(
                    modifier = androidx.compose.ui.Modifier
                        .fillMaxWidth()
                        .clickable {
                            runCatching {
                                ghCtx.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(app.myspoti.engine.BuildConfig.PROJECT_URL),
                                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Text(
                        text = "GitHub (IMA)",
                        style = com.music.spotui.ui.immersive.Immersive.Body,
                        color = com.music.spotui.ui.immersive.Immersive.Text,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Accounts

/** The Spotify accounts kept on the phone ([com.music.spotui.ui.components.AccountsList]), and signing this one out. */
@Composable
private fun AccountsPage(back: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Passing the setup to or from another of the user's devices (a QR code, the same Wi-Fi).
    var passSend by remember { mutableStateOf(false) }
    var passReceive by remember { mutableStateOf(false) }
    if (passSend) com.music.spotui.pass.PassSendFlow { passSend = false }
    if (passReceive) com.music.spotui.pass.PassReceiveDialog { passReceive = false }
    val isTv = remember { ctx.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK) }
    ImmersivePage(title = stringResource(R.string.accounts_title), onBack = back) {
        // The account provider: where extension plays are counted and the library is read from (one at a time).
        immersiveGroup("account", headerRes = R.string.settings_account_provider_title, footerRes = R.string.settings_account_provider_detail) {
            for (id in app.myspoti.api.account.AccountProviders.OFFERED) row {
                ImmersiveChoiceRow(
                    com.music.spotui.ui.components.accountProviderLabel(id),
                    selected = com.music.spotui.data.preferences.AccountProviderPref.id == id,
                    onClick = {
                        com.music.spotui.data.preferences.AccountProviderPref.set(ctx, id)
                        if (id == app.myspoti.api.account.AccountProviders.SPOTIFY &&
                            !ctx.getSharedPreferences("myspoti_prefs", android.content.Context.MODE_PRIVATE).getBoolean("LoggedIn", false)
                        ) {
                            com.music.spotui.di.SessionActions.openSpotifyLogin(ctx)
                        }
                    },
                )
            }
            if (com.music.spotui.data.preferences.AccountProviderPref.id == app.myspoti.api.account.AccountProviders.YTMUSIC) row {
                val ytm = com.music.spotui.di.YtmRuntime
                var signingIn by remember { mutableStateOf(false) }
                ImmersiveGroupRow(
                    title = stringResource(if (ytm.signedIn) R.string.settings_ytm_sign_out else R.string.settings_ytm_account_title),
                    detail = stringResource(if (ytm.signedIn) R.string.settings_ytm_signed_in else R.string.settings_ytm_signed_out) + "\n" +
                        stringResource(R.string.settings_ytm_sync_note),
                    destructive = ytm.signedIn,
                    chevron = !ytm.signedIn,
                    onClick = { if (ytm.signedIn) ytm.signOut() else signingIn = true },
                )
                if (signingIn) com.music.spotui.ui.components.YtmSignInDialog(onDismiss = { signingIn = false })
            }
        }
        // Songs an extension streams, played by the chosen provider too (unheard): counted there.
        if (com.music.spotui.data.preferences.AccountProviderPref.id != app.myspoti.api.account.AccountProviders.NONE) immersiveGroup("listen-sync") {
            row {
                ImmersiveSwitchRow(
                    stringResource(R.string.settings_connect_mirror_title),
                    checked = com.music.spotui.data.preferences.ConnectMirrorPref.on,
                    onChecked = { com.music.spotui.data.preferences.ConnectMirrorPref.set(ctx, it) },
                    detail = stringResource(R.string.settings_connect_mirror_detail),
                )
            }
        }
        immersiveGroup("accounts") {
            row { com.music.spotui.ui.components.AccountsList() }
        }
        immersiveGroup("sign-out") {
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.connect_device_menu_logout), destructive = true,
                    onClick = { com.music.spotui.di.SessionActions.logout(com.music.spotui.di.Graph.app) },
                )
            }
        }
        immersiveGroup("pass", headerRes = R.string.pass_section) {
            // A TV has no camera: it only receives.
            if (!isTv) row { ImmersiveGroupRow(stringResource(R.string.pass_send), detail = stringResource(R.string.pass_send_detail), chevron = true, onClick = { passSend = true }) }
            row { ImmersiveGroupRow(stringResource(R.string.pass_receive), detail = stringResource(R.string.pass_receive_detail), chevron = true, onClick = { passReceive = true }) }
        }
    }
}


/** A whole number of seconds from 0 to 90 with − and +; 0 reads as [zero] ("Automatic", "No limit"). */
@Composable
private fun DurationStepper(title: Int, value: Int, zero: Int, onChange: (Int) -> Unit) {
    val steps = listOf(0, 2, 4, 6, 8, 10, 12, 15, 20, 25, 30, 40, 50, 60, 75, 90)
    val at = steps.indexOfFirst { it >= value }.let { if (it < 0) steps.lastIndex else it }
    val label = if (value == 0) stringResource(zero) else stringResource(R.string.settings_automix_seconds, value)
    ImmersiveGroupRow(
        stringResource(title),
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = at > 0, onClick = { onChange(steps[at - 1]) }) { Text("−", style = Immersive.Headline) }
                Text(
                    text = label,
                    style = Immersive.Body.copy(color = Immersive.TextSecondary),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                TextButton(enabled = at < steps.lastIndex, onClick = { onChange(steps[(if (steps[at] == value) at + 1 else at).coerceAtMost(steps.lastIndex)]) }) { Text("+", style = Immersive.Headline) }
            }
        },
    )
}
