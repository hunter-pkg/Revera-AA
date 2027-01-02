# Changelog

## 0.34.0-beta.7

* Reduced cold start and post install warmth by skipping eager Spotify Native Engine startup when audio extensions lead, warming only the active track at launch, and staggering initial queue, cover, and library precaching
* Read initial Android thermal status on startup and paused background cover preloads under light thermal warmth when Thermal Guard is enabled

## 0.34.0-beta.6

* Fixed music starting by itself several minutes after pausing when Android reclaims an idle background audio decoder, preserving the paused state and full queue until the next Play, Next, or queue tap

## 0.34.0-beta.5

* Fixed Android Auto cold autoplay wiping a restored playlist or radio queue down to a single track
* Made Android Auto autoplay start immediately when audio extensions or downloads are ready instead of waiting for Spotify engine registration
* Prevented Android Auto autoplay from hijacking playback when another audio app is already playing, or overriding a manual pause
* Fixed cold resume of a downloaded track dropping streamed songs after it when online
* Sped up synced lyrics loading by cancelling unused slower backup lookups once a match wins, fixed romanization caching on partial results, and prevented stale lookups from overwriting cleared caches
* Capped Immersive player title and artist marquee scrolling to save battery when idle, fixed cancelled swipes leaving stale covers, and reduced Classic player recompositions during color transitions

## 0.34.0-beta.4

* Fixed playback resuming on its own if paused while a stalled stream reconnected
* Fixed hidden ("Not interested") tracks playing during crossfade or AutoMix transitions
* Stopped background crossfade and AutoMix timers when paused and lowered early AutoMix polling for cooler battery performance
* Fixed home screen widgets flashing old track lyrics, restarting lyrics downloads, lagging after seeking backward, or losing updates across threads
* Fixed media session staying inactive after sign out when kept bound by Bluetooth or Android Auto

## 0.34.0-beta.3

* Fixed Previous button and album cover right swipe getting stuck on Track 2 after restarting the app
* Fixed home screen widgets staying on the Pause icon when closing the app from Recents
* Fixed Classic look album art swipe getting stuck after swiping back on Track 1
* Reduced phone heat on all devices by pausing widget lyric updates while IMA is open on screen and cutting startup widget redraws

## 0.34.0-beta.2

* Fixed phone heating by stopping idle glass redraw loops, reducing shader and shadow load, and pausing widget updates when the screen is off
* Fixed the Previous button getting stuck after force closing and restarting the app
* Fixed the "View profile" button under your name in the profile menu
* Made the Home greeting card compact with a single play button on the right while keeping the time of day theme artwork
* Includes all beta features: 3 home screen widgets (1x1, 2x1, 4x2) with widget settings, Repeat All Track 1 wrap, album art swipe to previous anytime, and the optional "Always skip to previous track" setting

## 0.34.0-beta.1

* Added 3 home screen widgets (1x1, 2x1, and 4x2) with widget settings
* Fixed the Previous button when switching from Spotify fallback tracks
* Pressing Previous on Track 1 now loops to the last song when Repeat All is on
* Swiping right on album art now goes straight to the previous song anytime
* Added an optional "Always skip to previous track" toggle in Playback Settings
* Updated the Android TV app banner

## 0.33.0-beta.1

- Public IMA Beta channel (`music.ima.beta`), installs side by side with stable IMA and receives beta updates only
- Added Pass QR setup on Android TV (Welcome screen and TV Settings)
- Fixed Pass QR receiver socket startup and TV D-pad focus layout

## 1.3.2

* Fixed the Previous button failing to switch back to the previous track when a song falls back to Spotify playback.

## 1.3.1

- New modern UI and redesigned settings
- Smoother playback and faster song skips
- Instant album art loading
- Bug fixes and performance improvements

## 1.3.0
• Faster startup and near instant track skipping with automatic 3 track preloading on Wi-Fi and mobile data.
• Built in Ima-Flow audio source is now enabled by default for high quality streaming and offline downloads, with automatic Spotify fallback.
• Nearly 50% smaller APK download size (~30 to 32 MB) with full support for older and newer Android phones.
• Bug fixes and performance improvements.

### Which file should I download?
• **Most Android phones:** `IMA-1.3.0-ARMv8.apk`
• **Older 32 bit phones:** `IMA-1.3.0-ARMv7.apk`
• **Universal (all phones):** `IMA-1.3.0-universal.apk`
• **Android TV:** `IMA-1.3.0-TV.apk`

## 1.2.2
• Bug fixes and performance improvements.
• Cleaner, simpler setup and welcome screen.
• Smoother loading screen when opening Home.

## 1.2.1
• Improved Android Auto and Gemini voice command support.
• Smoother playback, faster skipping, and better Song Radio handling.
• General bug fixes and stability improvements.

## 1.2.0
**Revera AA is now IMA**

• **New identity:** Renamed from Revera AA to **IMA** across the app, onboarding, notifications, and settings. Your login, playlists, offline downloads, and Android Auto setup stay intact.
• **New icon & onboarding:** Replaced the launcher, splash, monochrome, and notification icons with the new violet to orange IMA symbol on pure black, paired with a matching onboarding screen.
• **Morphe update check:** Morphe patched installs now wait until the matching Morphe patch release is published before showing an in app update alert.
• **New official site:** Moved the official site and 400+ car guide to https://hunter-pkg.github.io/IMA/.
• **Cleanup:** Removed extra About links and cleaned up the Settings GitHub button.

### Which file should I download?
• **Most Android phones:** `IMA-1.2.0-ARMv8.apk`
• **Older 32 bit phones:** `IMA-1.2.0-ARMv7.apk`
• **Universal (all phones):** `IMA-1.2.0-universal.apk`
• **Android TV:** `IMA-1.2.0-TV.apk`
• *(Duplicate `Revera-1.2.0-*.apk` files are included on this transition release only so existing `v1.1.9` installs update automatically.)*

## 1.1.9
• Bug fixes and performance improvements.

## 1.1.8
• Bug fixes and performance improvements.

## 1.1.7
• Offline recovery: Fixed playback automatically starting after Airplane Mode or network drops when music was already paused.
• Rapid skips & lyrics: Suppressed intermediate track audio during fast skip bursts, tightened skip settling, debounced background lyrics prefetch, and cooled down failing 401/403 lyrics providers.
• Song Radio & queue: Anchored playlist end radio to the playlist or album first, prevented Track 1 flashes and stale cover art on handoff, and kept reordered queue tracks in sync before skipping.
• Stability: Cleaned up ExoPlayer release thread teardown and removed the unused ONNX Runtime telemetry initializer on startup.

## 1.1.6
• Morphe updates: Detects Morphe patched installs and adds Open Morphe and Download APK actions in the update prompt to protect your Spotify icon and login.
• Performance: Faster song startup and rebuffer recovery by deferring non critical like checks, Connect device scans, and uncached notification cover decoding off the initial audio burst.
• Playback & TV: Hardware volume buttons always control media volume, Android TV adds Audio Sources priority settings with smoother seek and lower memory usage, and Spotify Connect ad mute restores reliably.
• Stability & Security: Hardened Blend/playlist cache sync, YouTube Music sign out cleanup, offline key protection, and network security checks.

## 1.1.5
• Fixed Android Auto Queue: Switching playlists or asking Gemini for a Daylist now clears the old list and shows the right upcoming songs right away, even when your phone stays locked.
• Smoother Song Radio handoff: Fixed an issue where the first Song Radio song could pause and restart right after a playlist finished.
• Steadier playback on mobile data: Added a small buffer cushion for slow network moments while keeping fast song starts and instant skips intact.

## 1.1.4
• Performance: Reduced first song startup delay by prewarming DRM setup in the background and tightening player start buffering.
• Performance: Removed delay on Next and Previous taps and made automatic track transitions start immediately.

## 1.1.3
• Bug fix: Updated the installed app display name to IMA.
• Bug fix: Fixed update checks on startup and re-shows skipped updates every time the app is opened.

## 1.1.2
• Bug fix: Fixed a false "signed out of Spotify" error when opening albums or artists from search results.
• Performance: Made search faster and more responsive by prioritizing Spotify search directly and reducing input delay.

## 1.1.1
• Modern Home UI with ambient glow.
• Framed square album art and cleaner player controls.
• Android Auto steering wheel skip fixes, stable queue button.
• Bug fixes and performance improvements

## 1.0.17

- **Android Auto Auto-Play Toggle**: Choose in Playback settings whether music starts automatically on Android Auto connect.
- **Android Auto Play Queue**: Restored the Play Queue list and tap-to-jump support for playlists and Song Radio.
- **Faster Cold-Start Playback**: Prewarms native audio as soon as the session is ready for quicker first-tap playback.
- **Background Battery Prompt**: Added a one-tap battery optimization prompt to keep background playback reliable.
- **Song Radio Transitions**: Fixed Track 1 briefly flashing before Song Radio starts at the end of a playlist.
- **Network & Airplane Mode Recovery**: Pauses cleanly offline and resumes audibly on reconnect without hijacking other devices on the same account.
- **Audio, Volume & Stability**: Fixed local volume bar/key sync, Android 17 background audio startup, phone call pause/resume, rapid skip loops, Library/Liked Songs scrolling past page 1, and buffering timer accuracy.

## 1.0.16

* Updated app display name to **IMA** to distinguish it clearly from official Revera.
* Updated launcher icon with the new IMA Android Auto badge.

## 1.0.15
* **In App Updater Repository Update:** Updated the built in GitHub Releases updater and verification checks to `hunter-pkg/Revera-AA` so future releases prompt automatically inside the app.
* **Upgrade Note:** Users on v1.0.14 or earlier need one manual install of v1.0.15 without uninstalling; v1.0.16 and later will prompt with **Update available** inside the app.

## 1.0.14
- In-app updates via GitHub Releases: enabled automatic and manual update checks against `hunter-pkg/Revera-AA`. Existing `v1.0.13` users need to install `v1.0.14` manually once; future releases will prompt with **Update available** inside the app.
- TV branding sync: replaced the upstream Orpheon Android TV banner with Revera branding (`caruno-git#51`).
- Second Phone Remote Control (Passenger Mode): documented controlling active Android Auto playback from another phone logged into the same Spotify account.

## 1.0.13
- Android Auto active indicators: add circular indicator dots under Shuffle, Song Radio, Repeat All, and Repeat One so active states remain clear on Android Auto's monochrome bar.
- Live Song Radio highlight: detect active Spotify Song Radio and Artist Radio playback in NowPlayingInfo so the Song Radio button highlights while radio is playing.
- Documentation & public release: highlight Gemini voice playback support (available on Android Auto while Revera AA is already playing or running in the background on Android Auto) and clarify this is an independent Android Auto-only build with no changes to the phone app.

## 1.0.12
- Android Auto & Gemini support: public stable release with Gemini voice search and playlist playback on Android Auto (active while playing or running in the background on Android Auto).
- Fix missing Android Auto tab icons in signed release builds by keeping `aa_ic_*` and `msp_ic_*` drawables via `res/raw/keep.xml`.
- Fix Android Auto Queue displaying stale radio tracks after switching playlists or songs.
- Increase CI release build heap allocation for reliable public builds.

## 1.0.11
- First independent public stable fork build (`app.revera.aa`) focused solely on Android Auto usability and accessibility, with isolated app data and upstream update checks disabled.
- Add Android Auto Now Playing **Start Song Radio** and **Repeat** controls alongside Like and Shuffle.
- Add Android Auto Gemini/voice playlist search, playlist shuffle, `onPrepare` startup prewarm, and playlist autoplay radio fixes.

## 1.0.10

- **Spotify playback**: Pause now controls the Web Player when it is playing instead of sending the command to an idle native engine.
- **Search playback**: tracks opened from search keep accurate playback state when Spotify metadata is disabled.
- **Podcasts and audiobooks**: chapters, show navigation, progress and playback context now work consistently across Classic, Immersive and TV layouts.
- **Liked Songs genres**: genre filters can be used while browsing and playing Liked Songs.
- **Immersive lyrics**: fullscreen lyrics animate into and out of the player.
- **Community**: updated every Revera Discord link to the current invite.
- **Playback**: Music no longer pauses by itself when a mirrored Spotify song starts unheard in the Web Player and Android sends a pause to our media session.

## 1.0.9

- **Spotify code sign in**: send and confirm email-code requests through a dedicated transport while retaining the embedded sign in page and its session cookies.
- **Verification note**: code delivery was verified; full sign in and session retention remain pending confirmation.


## 1.0.8

- **Updates**: Revera now checks for updates on its own Forgejo and downloads APKs directly from the release server. Install this version over 1.0.7 to switch to the new source.

## 1.0.7

- **Lyrics appearance**: choose text size (70 140%) and a pastel text colour in Lyrics settings in either layout, with an Automatic option to restore the original colours.
- **Home recommendations**: choose Spotify, YouTube Music or both without changing the playback source. YouTube Music uses the connected session for its home shelves.

- **Search**: replacing a query while typing no longer treats the cancelled request as a failed search.

- **Lyrics readability**: reserve a separate side rail for Immersive romanization and translation controls so long, wrapped lyrics cannot scroll behind them.
- **Lyric sources**: word-synced lyrics can use matching translations from the already-requested catalogues in priority order, even when the catalogue has no backing vocals.
- **Lyrics**: a recording with romanized lines can now also show matching translations supplied by another lyrics source.

- **Queue search**: the Immersive queue page can now filter upcoming songs by title or artist without changing playback order.
- **Dynamic queue mood chips & Surprise Me**: choose `Spotify`, `YT Music`, or `Both` as the recommendation provider for the queue, reshape upcoming tracks by mood/genre (including `Similar` and `Familiar` seeded from the whole queue) without interrupting playback, or launch a one-tap Surprise Me mix from both the Classic and Immersive queue screens.
- **Playlist suggestions provider**: choose `Spotify`, `YT Music`, or `Both` in the playlist Add Songs recommendations view.
- **Save queue as playlist**: save the current queue directly as a Spotify playlist from both the Classic and Immersive queue headers, with options to include or exclude the current track and upcoming context (saving only manually queued songs).
- **Per-output audio profiles & expanded Stats for Nerds**: configure streaming quality per audio output (USB DAC, wired headphones, Bluetooth, speaker) with automatic switching on device connect/disconnect, and view Audio API, resampling, bit-perfect, and active profile status in Stats for Nerds.

- **Lyrics translation**: if a requested translation fails, the player now shows an error instead of silently dismissing the loading indicator.

- **Temporary media cache**: optional clearing of the previous session's streamed media when the cache first opens after restarting the app. Downloads, artwork and account data are kept; disabled by default.

- **Local lyrics**: cached lyrics now distinguish recordings by full artist credits, album and duration when there is no track ID.

- **Album artwork**: enable a gentle looping zoom on the playing cover in Classic or Immersive. It uses the cover itself, not a video.
- **Lyrics controls**: align the Immersive player's romanization and translation toggles vertically along the right edge.
- **Classic queue screen**: find upcoming songs by title or artist without changing playback order.

- **Playback speed**: adjust locally played songs from 0.5× to 2× directly in the player menu. Episodes open the podcast speed slider in both layouts.

- **Spotify search**: a failed category no longer discards successful results from the other music categories.

- **Spotify Connect volume**: playback recovery no longer assumes 100% volume when connecting to a device with no known volume setting.

- **Voice search**: dictate a query with the device's speech recognizer and see results directly in Classic or Immersive Search. Google Search is no longer required.

- **Playback**: retrying an extension stream no longer forces playback to resume if you paused while the source was being resolved.
- **Extension queue notifications**: extensions granted playback events can receive the next five published queue entries, including queue changes, without polling Spotify's queue API.
- **Immersive player controls**: optionally hide the drag handle, add a Stats for nerds shortcut, or show Canvas without playback controls. Tap the video to bring the controls back.

- **Native Spotify playback**: fixed a case where the player stayed silent after an ad break even after Spotify made the next song available.
- **Local Spotify ad blocker**: enabled ad host filtering, state-machine ad transition rewriting (`advance -> skip_next`), pre-end ad bypass, reload fallback on stuck ads, and native engine `ad_disallow` recovery for local free-account playback in addition to Spotify Connect.
- **Multi-line lyrics preview**: in Lyrics settings, choose whether the Immersive player scrolls 1, 2 (current + next), or 3 (previous + current + next) lines inside a fixed lyric strip above the track title.
- **Immersive UI & translations**: replaced the playlist/album track sort dropdown with a glass bottom sheet (`ImmersiveGlassSheet`) and added missing Simplified Chinese settings and badge translations.
- **Badges**: allow redeeming and refreshing badges using the cached account ID when the WebView profile is not ready yet, and replace the active badge when redeeming a new code.
- **A-B loop**: set, fine-tune (`-1s`/`+1s`), and clear A B loop points from the Now Playing track menu or directly via the player scrubber pill across local, extension, Spotify, and Cast playback.
- **Android TV improvements**: added **Night Blackout** screen-off mode (wakes on any remote key), **Sleep Timer**, a **Settings** tab (Spotify Connect sync, Autoplay, Battery Saver, Sign Out), Search/Clear remote buttons, and enabled Spotify Connect Wi-Fi phone steering by default on TV.
- **CDN & VPN reliability**: added a 4 s timeout on native Rust CDN fetches with instant fallback to Android `HttpEngine`/Cronet, shorter Rust connection pool timeouts, and host penalty reset when all CDNs fail (fixes long startup delays and VPN-switch skips).
- **Playback & Connect fixes**: restored extension audio source priority (`spotifyFirst = false`), fixed Autoplay continuing when disabled, fixed tapping a track in a list while connected to a remote Spotify Connect device, prevented AutoMix stutter during rapid manual skipping, fixed ghost `NativeAudio` devices staying active across restarts, prevented false-positive `skip chain` pauses on rapid user skips, and unblocked extension title/artist matching when Spotify WebView is not ready for ISRC lookups.
- **Packaging**: unified `app.revera.dev` as the default `applicationId` across all builds and aligned Android audio native libraries for 16 KB page sizes.

## 1.0.6

- **New Revera launcher icon**: vector **R** mark across all accent icon variants (`green`, `blue`, `orange`, `pink`, `purple`, monochrome, and Wear OS).
- **Word-by-word inline lyrics**: live swept word-by-word fill directly in the player's lyric strip above the track title (with line-by-line fallback).
- **Spotify Connect PC control**: fixed `next`, `previous`, `pause`, `resume`, and `seek` when transferring playback from Revera to a PC or remote Connect device.
- **Mixed playlists**: local device files and Spotify tracks in the same playlist now stay in a unified queue and hand off cleanly between `LocalPlayer` and Spotify.
- **Lyrics & BetterLyrics**: added **BetterLyrics** word-by-word provider, fixed Classic lyrics action bar wrapping on wide translations, and fixed empty/whitespace word lists hiding the active line.
- **CDN failover & reliability**: penalized slow or failing Spotify CDN hosts so subsequent chunks/tracks stay on fast CDNs, added cold-start `library.contains` retry on `page ready`, online listen sync for downloaded Spotify tracks, `Music during calls` focus handling, and hardened badge signature verification.

## 1.0.4

- **BitChord Immersive Player & dynamic track colors**: full-bleed edge-to-edge hero cover with bottom dissolve, vivid reflected artwork backdrop, live synced lyric preview strip above the seek bar, centered `Lossless` / `Hi-Res Lossless` shimmer badge, rounded BitChord transport glyphs, clean bottom action bar, and dynamic track-tinted mini-player & app-wide accents.
- **Hide podcasts**: new `Hide podcasts` toggle in Display settings removes podcasts, shows, and episodes from Home, Search, Your Library, Recently Played, What's New, and Android Auto.
- **Playlist & library sharing**: direct Share button on playlist and album headers, in Your Library item menus, and in Blend, YouTube Music, and local playlist menus.
- **32 bit Android (`ARMv7` / `armeabi-v7a`)**: full native audio CDN transport and release APKs alongside 64 bit (`ARMv8`), `universal`, and `TV`.
- **Podcast playback speed**: works across native audio, Web Player, and offline downloads (`0.5×` `3×` slider and presets), remembered across episodes while keeping music at `1×`.
- **AutoMix long tracks**: analysis ceiling raised from ~8 min to **18 minutes** (`largeHeap`, chunked mel spectrogram, and mono fallback on low-memory phones).
- **Skip buttons & player reliability**: fixed Connect command lock deadlocks, cold-start and slow-extension skip drops, single-song `Next` continuation, double-tap `Previous`, interactive cover-swipe + button transitions, and crash/double-start bugs.

## 1.0.0

- **Myspoti is now Orpheon**, the name the community chose. It installs as a new app next to Myspoti: sign in again and add your extensions back, then Myspoti can go. Myspoti 2.4.1 offers to install it. The icon is a placeholder until the real one is made.
- **Sign in a computer from its QR code** with the phone's camera, and the first launch asks which music account you use (Spotify, YouTube Music or none) before any sign in.
- **Smoother listening**: the mirror of your plays on Spotify stays on its song (no more jumping back to the playlist's song or pausing by itself), the music pauses again for calls and other apps, and an extension's song no longer cuts off when the extension switches to another version of the file.
- **Less battery**: the Spotify mirror is no longer decoded when it is muted, and the song's Canvas video gives its decoder back while the app is in the background.
- **AutoMix**: the player's motion after a mix plays smoothly.
- **Music videos** are found again on phones (they never were in the previous builds).
- **Genius** can be turned off in Settings, Lyrics: nothing is asked of Genius then.
- **Fixes**: the player's controls stay in place on a phone held upright, a queue song carried past the top of the list goes to its head, the Classic search hint sits after the magnifier, the search cursor no longer shows through the player, "Not on Spotify" only when Spotify said so, and the Immersive invitation is not shown again right after the first launch.

## 2.4.0

- **AutoMix**: two decks and a whole-song analysis mix the next song in on the beat, in both players, with a new engine that plans each transition: where the next song comes in, for how long and how the sound changes hands (you can turn it off in Settings). Next can do a real mix too (Settings: Cut, Quick mix or Real mix). Faster analysis, a faster start after leaving the app, a gentler tempo lock, and the speed coming back to normal slowly.
- **Android TV**: Myspoti is in the TV launcher, with a short version for the remote (Library, Liked Songs, Search and the player).
- **New releases** of the artists you follow in a notification (Settings, on by default), and a **What's New** page behind a bell on Home.
- 🈁 **Romanized lyrics** read apart from a translation, and extensions can now provide them.
- ⏭**The next song kept ready**: songs from audio-source extensions go through the media cache (256 MB by default) and the next one is read whole ahead off mobile data, so it plays through a dropped network.
- **Several Spotify accounts**, a **Friends** tab, **Jam** joined by link or QR, **Live Radio**, voice search, SponsorBlock for podcasts, spatial audio, and your own playlists reordered by hand.
- **Share an album** from its menu; a guide to extensions linked from the Extensions page.
- **Faster**: the client token kept across launches, lists read four pages at a time, a source's status checked behind the song instead of before it, the audio sources started first at launch, and covers that wait for slow networks.
- **Fixes**: seeking in the Immersive player after a song change no longer skips to the next song; shuffle on a long extension list no longer freezes the app; a song stuck at 0:10 on a stale token reloads instead of retrying for minutes; resuming with Tidal or another source after a relaunch; Podcasts and Documentaries no longer empty; Home refreshed; the birth month at sign-up; a soundbar's volume left alone (#159); the dark search field (#157); the tab bar's glass while changing tabs (#172); music paused during a phone call; playlists picker no longer loading for a minute (#145); Android Auto and Bluetooth controls (#142, #151); and the bugs reported on Discord and Reddit.
- Translations of everything new.

- **AutoMix**: two decks, a whole-song analysis, and plan-based transitions on by default for the beat blend style, with a switch in Settings (see `docs/automix/`). The largest speed change of a locked mix is 9.5 %. The mixes' EQ is applied, the player's page is kept on a cold start, and the analyses wait for it.
- **What's New** page behind a bell on Home (PR #162, andreiP4). **`lyrics-romanize` hook** for extensions (PR #165, Illumye), and romanizations set apart from translations (PR #166, Illumye).
- **Tab bar**: keeps its glass while the tabs change (PR #176, noNameDS09). Classic search hint in the theme's muted colour (PR #170, Ashishranjan980).
- **Fixes from Discord**: Myspoti shuffle's new order waits for the next song; music paused during a phone call; no "Advertisement" label on extension and local songs; Next on another device stays there; shuffle in the media session; playlist pickers kept across restarts.
- **Friend activity** in more languages (from PR #126, Raitofod). TV: Ko-fi and GitHub Sponsors as QR codes.
- Everything else in the short changelog's 2.4.0 section.

## 2.3.0

- **Repeat the song for good** is back, with Repeat once as a fourth mode.
- **Myspoti shuffle** (Settings, Playback, off by default): every song of the list once, in a really random order, before any comes back.
- **Equalizer**, playback speed and skip silence for extension, downloaded and device songs, and **Stats for nerds** in the player's menu.
- **Extensions bring their own settings** to Playback and Downloads: the first source of the order shows its own (its quality, per network), and an extension above Spotify replaces Spotify's quality settings there.
- **Switch the source from the player**: the quality sheet lists Spotify and your audio extensions; the one you pick plays this song at the same spot and the next ones, until Myspoti restarts, with Back to my order.
- **Library**: a By me filter, a Podcasts filter with every show you follow, and New episodes of them.
- **Lyric translation** in the Immersive player; the liked star and the download mark on Immersive song rows.
- ⬇**Downloads and Spotify**: a downloaded song also plays muted on Spotify when you are online, so it counts and your devices see it (Settings, Playback); likes made offline are kept per account and sent as soon as Spotify answers; deleting downloads while they play no longer stops playback.
- **Chromecast** plays Spotify songs too, through Spotify's own receiver.
- **Liked Songs** first in Home's shortcuts; switches in Settings, Display to hide the player's lyrics preview, its source line or its capsule; the keyboard closes when you tap a search result; a tap on an installed extension in the store opens its full page.
- **Fixes**: no run of skips or the wrong song after an ad, a pause during an ad stays a pause, a tap on the title opens the album for every song, playback on a locked Samsung explained in Settings, and the issues found by a code audit (downloads never removed when the app reads a backup index, safer file writes, stale page answers ignored, masked secrets in the diagnostic, a hardened Cast server and updater).
- **One APK per phone architecture** (arm64-v8a, armeabi-v7a), lighter to download: the in app update takes yours, and Obtainium users set the new APK filter from the README.
- **Brazilian Portuguese**, and translations of everything new.

- **Repeat**: four modes again (off, all, the song for good, the song once), on Spotify, extension, downloaded and device songs; the mode chosen on an extension song is kept.
- **Myspoti shuffle** (opt-in): the whole list drawn once (Fisher-Yates, every page loaded first), the tapped song first, the order sent to the page with Spotify's shuffle off; songs tapped or queued go next; a free account that imposes Spotify's shuffle keeps it, with a notice.
- **Equalizer** (10 bands, preamp, 14 presets, a limiter), speed 0.5-2x and skip silence for everything ExoPlayer plays; byte-exact bypass when off or flat; filters adapted from BitChord (GPL-3.0, see THIRD_PARTY_NOTICES.md). Away from 1x the muted Spotify mirror pauses.
- **Stats for nerds**: codec, container, sample rate, bit depth, channels, bitrate, file size, buffer, output device and processing for local playback; device, mirror, requested quality and what the page announces for Spotify.
- **Extension settings in Playback and Downloads**: manifest `section`, `role: "quality"` and `perNetwork` (API.md section 2, feature `settings.section`, `setting` event with `network: true`, runner `--network cell` and `--set key@cell=`); the first source of each order shows its settings, an extension above Spotify hides Spotify's quality rows.
- **Source picked in the player**: a Source section in the quality sheet (Immersive and Classic renderings) puts an audio source first for the session only (in memory, never in the saved order); the song is asked there alone first and replayed at the same position, or goes on unchanged with a notice when that source lacks it; a temporary tag on the source line and in Settings, Playback, with Back to my order; extension settings follow the effective order.
- **Small fixes**: Liked Songs tile first in Home's shortcut grid (no duplicate, Spotify's own tile opens the Liked page); Display switches for the Classic lyrics preview, the source line (both looks; Sound quality then in the player's menu) and the Immersive capsule (Listen on then in the menu); the keyboard closes on a search result tap (search and find in a list); the store opens an installed extension's full page; the Immersive find in a list no longer crashes when the filtered list grows back; a source picked while paused stays paused; a Spotify session lost without signing out clears the known account id, re-read before any like is sent or downloads are claimed.
- **Library**: By me chip (playlists you own), Podcasts chip with every followed show (shows never reached the library before), New episodes page (the show page's own request, 30 min cache).
- **Immersive parity**: lyric translation button, liked star and download mark on song rows, a tap on the title opens the album of any song (extension and downloaded songs included).
- **Downloads**: muted Spotify mirror for downloaded songs with a Spotify id when online (setting, on by default); deleting downloads while they play swaps the queued files for their source or skips them, and a missing file never stalls playback.
- **Likes**: the offline outbox is kept per Spotify account, one sender at a time, permanent refusals dropped and transient ones retried with a bounded backoff; every like says in the diagnostic what became of it.
- **Playback after ads**: a command explains one song change only, so the skip-chain guard fires; three refused licences (403) in 10 s pause once with a message instead of reloading in a loop; a play after a reload waits for the new page's Connect device; a song picked during a reload or an ad is kept; the app's own 429 carries CORS headers and Retry-After; a pause during an ad holds until the user resumes, then plays the last song picked.
- **Background and Cast**: power section and screen-off probes in the diagnostic, failed foreground starts logged, a Samsung "Never sleeping apps" hint, the idle 3 s loop sleeps when nothing plays; Chromecast plays Spotify songs through Spotify's receiver; Cast discovery can no longer stay stuck.
- **Code audit fixes**: no file purge when the downloads index comes from its backup (unlisted files kept in recovered/), a failed restore of an account's downloads is retried instead of stamped, extension packages and caches written safely, encryption migration and account moves under one lock, sign out cancels pending transports, bridge calls to a gone page fail at once, stale relay replies ignored, the legacy JS bridge requires a per-page token, https-only navigation, tokens and e-mails masked in logs, Cast covers capped at 5 MB and slow headers timed out, updates pick only their own channel's APK and clean up after a failure. Characterization tests for ads, reloads, the queue sync and the mirror.
- **Support reminders** every 8 to 12 days, drawn per person.
- **Releases**: betas tagged in strict semver above the last stable (`tools/check_tag.py`), APKs named `myspoti-beta-*` and `myspoti-stable-*`; Obtainium setup in the README. CONTRIBUTING.md added. Then one APK per ABI, built twice with `-Pabis` under the same versionCode, `myspoti-<beta|stable>-<version>-arm64-v8a.apk` and `-armeabi-v7a.apk` (no x86, no universal APK); the update check takes the first of the phone's `Build.SUPPORTED_ABIS` that has one, an older release's APK without an ABI as before, and no APK for the phone opens the release page; the Discord post links arm64-v8a; Obtainium filters per ABI in the README.
- **Translations**: Brazilian Portuguese (`values-pt-rBR`), and every new string in 10 languages.

## 2.2.0

- **Chromecast** for extension, downloaded and device songs, without Google Play Services: Cast devices show up in the device picker and the song streams from your phone over your network.
- **Tablets, foldables and Samsung DeX**: a navigation rail in Classic, a side-by-side bar in Immersive, more grid columns, two-pane players, free rotation, resizable windows and keyboard shortcuts.
- **Android Auto**: Home, Library and Downloads tabs with artwork, search, Start radio, and downloaded songs that play offline.
- **Canvas in the Immersive player**: the song's clip plays behind the player and the cover opens into it.
- **Podcasts**: unplayed first or hide played, New marks on fresh episodes, played ticks and progress bars, and new releases of followed shows open the show.
- **Queue whole lists**: Play next and Add to queue for playlists, albums and Liked Songs. With an extension source, your queue follows on Spotify.
- **Lyrics**: tap a word to play from that word, lyrics from another catalogue no longer drift, and Genius notes in Immersive.
- **Repeat once**, and repeat one restarts at 0:00 on extension songs.
- **Smoother sound**: no click on skips and pauses, and a crossfade that really fades, extension, downloaded and device songs included.
- **Downloads belong to their account**: signing out puts them aside, signing back in brings them back.
- **Safer extensions**: their streams and downloads cannot reach your local network, every redirect is checked, Connect works with them below Android 13, and their errors are clearer.
- **Fixes**: the liked heart is right after a restart and after a like made in the official app; the audio source line no longer pushes the title up; shuffle and repeat always in reach in the Immersive player, with a landscape layout; clickable links in descriptions; song count next to a playlist's duration; artist releases in full date order; Spotify local files in playlists; and the bugs reported on Discord.
- Translations of everything new.

- **Chromecast without Google Play Services** for extension, downloaded and device songs: Cast devices in the device picker, a small CastV2 sender on the Default Media Receiver, songs served from the phone on the LAN behind a per-session token with Range support; Cast closes the connections it serves when it stops. Cast audio devices get the speaker icon in Connect.
- **Large screens**: window size classes, a navigation rail in Classic and a side-by-side floating bar in Immersive, more grid columns and centred pages, two-pane players, free orientation, resizable DeX windows, keyboard playback shortcuts.
- **Android Auto**: Home, Library and Downloads tabs with grids and artwork; search with playlists, albums and artists; Start radio on lists and artists; downloaded songs played from their files and browsable offline.
- **Immersive player**: Canvas behind the player (same lookup, cache and settings as Classic), the cover opening into it and fading back when the lyrics or the queue open; shuffle and repeat always in reach (#93); a landscape layout for songs and podcasts; the source line's room kept from the start so it fades in under the title; glass sheets opened from the player refract the player; the glass redrawn while a page settles.
- **Podcasts**: unplayed first / hide played in shows and Your Episodes, New marks since the last visit, a dot on followed shows on Home, played ticks and progress bars in both looks; Discover's new releases of followed podcasts open their show or episode.
- **Queue**: playlists, albums and Liked Songs queued whole (Play next, Add to queue, Library long press), each song through the player that can play it; while an extension song plays, songs queued here are queued on Spotify in the same order, with removals and moves.
- **Lyrics**: a tap on a word-synced line plays from the word tapped; word timings from another catalogue only moved onto Spotify's timing when the gaps agree (lyrics cache started afresh); lyrics hold while an extension song's audio loads; Genius notes in Immersive.
- **Repeat**: Repeat once; repeat one restarts extension songs at 0:00; the repeat tapped is kept on extension songs.
- **Sound**: a skip sends the command only once its fade is low (no click), the level guard leaves pause, skip and rise fades alone; Spotify crossfade fades that really fade; crossfade for extension, downloaded and device songs with blended covers and colours; recovery after ads and skips on slow networks (port of #74); no fragment of the previous song on a skip.
- **Liked state**: a restored song is checked with Spotify, a failed check is retried once and never written as "not liked", and the current song is checked again on return to the app and when the player opens (at most once a minute); one `liked check` line per check in the diagnostic.
- **Downloads per account**: put aside on sign out (not deleted) and brought back on sign in, older downloads given to the first account seen; download parts checked against Content-Range and file metadata.
- **Extensions**: media and downloads through a safe client (local and private addresses refused after DNS, redirects followed by hand and re-checked, headers dropped on another host, no https to http); optional structured outcomes with app-bounded cooldowns, only script bugs turn an extension off; HTTP bodies read with a charset name so Connect works below Android 13 (#98); update cards install same-version-code changes, with a filled Accept button.
- **Other fixes**: song count next to the playlist duration (#94); artist releases ordered by full release date; Spotify local files in playlists, played from a matching device file (#80); clickable links and decoded HTML entities in descriptions; one tap per artist in the player; cosmetics (#49, #75, #85, #86); Discord fixes (Connect volume, Shuffle pill, covers in Add to another playlist, search in Immersive Downloads).
- **Build**: `-Pabis=arm64-v8a` for single-ABI test APKs; dependency bumps (coroutines 1.11.0, material3 1.5.0-beta02, media 1.8.0, Gradle 9.8.2, ktor 3.6.0).
- **Translations** of the new strings in French, German, Spanish, Italian, Portuguese, Polish, Russian, Chinese and Greek.

## 2.1.0

The first stable release since 2.0.1, with everything from the 2.0.2 betas (their notes are below) and more.

- **New Immersive look** (optional, Apple-Music-like): Liquid Glass bars that fold away when you scroll, animated player and lyrics, glass sheets, and its own pages for albums, folders, local playlists, extensions and podcast episodes. Switch in Settings, Display; Classic stays the default. Each look keeps its own **accent colour** and shows only its own settings.
- **Extensions**: audio and download sources are extensions now, ordered as you like with Spotify among them, found on GitHub, GitLab and Codeberg. Safer: public hosts only, new permissions need your OK, a crash no longer takes the app down.
- **Spotify Connect with extension sources**: when an extension plays a Spotify song, the phone stays a Connect device. The official Spotify apps and your other devices see it and control it, and the song counts on Spotify through a real muted play at low quality. Turn it off in Settings if you prefer to save data and battery.
- **Plays count on Spotify**, Recents included. **Listening stats** and **friend activity**.
- **Collaborative playlists**: leave one, or manage it as the owner.
- **Fewer "Spotify refused to play this"** (402) and no songs skipping on their own; better ad blocking (more ad hosts, ads found by their metadata, reloads that stay silent).
- **Shuffle in Immersive** goes through shuffle, smart shuffle and off, as in Classic.
- **A song played from search** goes on with related songs, no longer with your Liked Songs.
- **Radios**: the playing-from header and the song title open the right page and album.
- **New onboarding**: how Myspoti works, then what extensions are and where to find them (shown once after the update too).
- **Easier taps**: wider back and profile buttons, and the glass bars no longer let taps through to the page.
- **Headphones and car**: 15 s skips for podcasts, Android Auto that keeps playing, background playback that keeps running.
- **Faster and lighter**: pages and Liked Songs kept on the phone, cached lyrics and searches, a smaller image cache, smoother lists and animations, Remove animations honoured everywhere.
- **More languages**: Chinese, Russian, Polish, Turkish, Indonesian, and Spanish for Argentina and Mexico.

Stable release of the 2.0.2 betas (see [release notes](#changelog) for their notes), plus:

- **Connect mirror for extension sources**: while an audio-source extension plays a Spotify song, the Web Player plays the same song muted at low quality as this phone's Connect device. Controls from other devices (official apps included) reach the local player through the track-playback state; transfers away and back, ads and page reloads are held; drift above 1.5 s is corrected. Setting in Playback (on by default, shown only with an audio-source extension).
- **Per-look settings**: one accent colour per look (seeded from the old one); each look's settings list only what concerns it.
- **Immersive pages**: album look-up, folders, local playlists, extensions store / detail / extension page, podcast episode player.
- **Immersive shuffle**: the list's Shuffle pill starts the list shuffled, then cycles shuffle → smart shuffle → off while it plays; the player's shuffle does the same.
- **Search**: a song played from search is played alone, without the list that last registered it (Liked Songs), so Spotify's autoplay follows.
- **Radios** (Classic): the playing-from header opens only real Liked Songs links; the song title falls back to the queue's album, then the track's album, then a name search.
- **Taps**: `wideClickable` (touch bounds expansion) on back buttons; profile buttons take the space around them; the Immersive top bars stop taps from reaching the page without cancelling their own buttons; Library grid feeds the bars' blur.
- **Ads**: DoubleClick's media CDN `s0.2mdn.net` blocked (from coldMEW/Hush, GPL-3.0); ads found by content type and ad ids; a playing muted ad is skipped before any reload; a reloaded page stays muted until a song plays.
- **Data and performance**: Liked Songs read in full once a day, album pages kept on storage, playlist songs reused for 5 min, search debounce and cache, lyrics memory and disk caches with background prefetch on unmetered networks, Glide disk cache at 150 MB with one shared 128 px decode, scrubber read in the draw phase.
- **Extensions API**: optional `attest` action (per-extension Android Keystore key with attestation), see docs/extensions/API.md section 10.
- **Release hygiene**: freeze watch only in beta and debug builds, no query strings in WebView log lines, a stable build fails without a signing key.

## 2.0.2-beta.8

- **Source order** (Settings, Playback and Downloads): put your audio and download sources in the order you want; each song is asked from top to bottom. Spotify has its own place too, first if you like. Each source shows only what matters, details on a tap. Installing a second source no longer clashes with the first.
- **Updates**: a Check now button in Settings, About, and the app looks more often (at most once an hour, again 10 min after a failed check).
- **Liquid Glass** on the top bar of every tab, with a rounded bottom; the blur follows tab changes live. Fixes going back from a playlist that stayed on the playlist.
- ↕**Immersive queue**: a dropped song goes straight to its place, without jumping back first.
- **Podcasts**: the headphone next and previous buttons skip 15 s forward and back (Settings, Playback).
- **Genius** song meanings in the Immersive look.
- **Safer extensions**: network calls limited to public hosts, an update that asks for more needs your OK, Spotify writes granted one by one, an extension crash no longer takes the app down.
- More texts translated.

## 2.0.2-beta.7

- **Real Liquid Glass** (Immersive): lens refraction, specular rim and a live blur of what scrolls behind, now also on phones with system window blurs off (Android 13+; live blur on Android 12). Softer springs and press feedback across the look.
- ⏭**Songs skipping on their own**: when Spotify drops several songs in a row, the app stops and tells you instead of chaining through your queue. Diagnostic reports now say why every song changed.
- ↕**Immersive queue**: dragged songs stay where you drop them, move between "Next in queue" and "Next from", and the list scrolls at the edges.
- **Sharp covers in Immersive** after opening the lyrics.
- **Accent colour** now applies to the Immersive look; no more click sound in its full-screen player; lyrics follow the song after a skip.
- ⏮**Previous** goes back a song instead of restarting it when tapped right after a skip.
- **Reopening the app** brings back the song from an extension or a download, its queue and position.
- **Clear button** in search fields.

## 2.0.2-beta.6

- **Update popup fixed**: it shows as soon as the app knows about the update, a stray tap no longer closes it, and after "Later" the update stays in Settings, About.
- **Settings in tabs** (classic look): Playback, Downloads, Appearance, Extensions, About. About shows your version and the update when there is one.
- **Extensions**: Refresh really refreshes now (no stale cache, real errors, update check of installed extensions). Extensions are also found and installed from **GitLab** and **Codeberg** (topic `myspoti-extension`). Uninstall an extension right from the list (trash icon), which now also clears its sign in and cache.
- **Android Auto**: playback started from the car no longer stops after a few seconds, and the car's buttons keep working.
- **Real crossfade** for songs played from extensions, downloads and device files (Settings, Playback). Spotify streams keep their fade out and in.
- **Sharp covers everywhere**: notification, lock screen, Android Auto, share card. Fixes a crash at playback start (#77).
- **Immersive look**: drag songs to reorder the queue, and the "playing from" source line is no longer cut off.

## 2.0.2-beta.5

- **New Immersive look** (optional, Apple-Music-like): glass tab bar and mini player that fold away when you scroll, animated player and lyrics, grouped Settings, glass sheets (Spotify Connect, queue, quality…). Offered at the first open after the update; switch any time in Settings, Display. Classic stays the default.
- **Lyrics** (Immersive): the new line loses its blur the moment it becomes current.
- **Sharp covers** in the player: the large image instead of a stretched thumbnail.
- **Background playback**: the player keeps running when you switch apps or turn the screen off.
- **"Spotify refused to play this" (402)**: commands sent like the browser's, a Chromium network retry after a refusal, and no more ghost copy of this phone among your devices. Still refused? Please send a diagnostic report from this version: it now opens with a short summary of the cause.
- ⏭**No more songs skipping on their own** when Spotify limits audio licences: the app waits instead of asking again.
- **Lighter diagnostic reports**: a third shorter, without the repeated lines.

## 2.0.2-beta.4

- **Download sources are extensions now**: the app no longer carries any download source. Install a download-source extension (Settings, Extensions) and downloads work as before: checked, encrypted, kept in Myspoti. Without one, downloads say so.
- **For extension authors**: the `download-source` hook, `playback` events (start, progress, pause, resume, seek, skip, end) and `spotify.raw.request` (docs/extensions/API.md).
- **Plays now count on Spotify**: once the device is registered, the play reports (melody) leave from the app itself.
- **Collaborative playlists, owner side**: remove someone as a collaborator or from the playlist, or stop the collab (with a warning). Invitation links stay valid until they expire.
- **No save button** on your own playlists.
- **Add a playlist or album to another playlist**, with the choice of what to do about duplicates.
- **Library filter chips**: playlists, artists, albums, songs.
- **Chinese, Russian and Polish**.
- **Listening stats**: top artists and tracks (4 weeks, 6 months, year), minutes per week counted on the phone, a "your #N artist" badge, and **friend activity**.
- **Music videos**: a switch to turn them off, and **picture-in-picture** for clips.
- **Songs played by an audio-source extension**: the player shows which extension plays and the quality it announces, the song shows at once with its large cover, lyrics, Canvas and like button, and the queue works as with Spotify (Play next, Add to queue, the song's radio after the last song). A song no extension has plays on Spotify instead of being skipped, and the next one goes back to the extension.
- **Faster starts with extensions**: the next song is prepared during the current one, and a source that is slow or down is left sooner.
- **Extensions say whether their source answers**: one that does not is shown inactive and skipped until it answers again. The extensions screens are simpler.
- **Likes and additions made offline** are sent when the network is back.

## 2.0.2-beta.3

- **Leave a collaborative playlist** you joined, from the playlist's menu, like on the web player.
- ⬇**Downloaded playlists play from your phone**: picking a song in a fully downloaded list plays its file, online too, instead of streaming it again.
- **"Spotify refused to play this"**: the diagnostic report now says much more about why Spotify refuses. If it happens to you, please send a report from this version.

## 2.0.2-beta.2

- **Playback works again**: beta.1 could leave Spotify's player without a device ("Device not found"), so nothing played. The page now starts exactly like in 2.0.1: the play reports leave from the page again, and the check for protected audio runs only after a play fails.
- Everything else from beta.1 stays (Recents, refused plays, ads, Connect, repeat, sign in, downloads, Android Auto, playlists, font).

## 2.0.2-beta.1

- **Your plays count on Spotify**: the report of what you really listened to now leaves from the app like the playback itself, so normal plays should reach your Recents and your Wrapped. Recents also no longer hides a play whose playlist or album row was not announced.
- **"Spotify refused to play this"**: a play Spotify acknowledges but never starts now goes on to the fallbacks instead of staying at 0:00.
- **Ads**: a song left paused right after an ad break starts by itself.
- **Spotify Connect**: while another device plays, Myspoti no longer seeks or skips on it, so the computer stops jumping tracks.
- **Repeat** keeps your choice after a new play or a reload.
- **No sound at all?** If your WebView cannot play protected audio, the app now says so and tells you to update Android System WebView and Chrome.
- **Sign-in**: a slow phone is no longer sent back to the login page in a loop.
- ⬇**Downloads**: slowed, remastered and featured versions are found.
- **Android Auto** no longer freezes on big libraries (300 items per folder).
- **The + button** of other songs is no longer checked because an own playlist plays.
- **Playlists without a cover** show the mosaic of their albums; big playlists show their controls sooner.
- **New font, Manrope**: Cyrillic and Greek text now uses the app's font.

## 2.0.1

- **"Spotify refused to play this"**: on the accounts where Spotify refused every play (free accounts on some phones and in some countries), a refused command is now sent again the way other web-player apps send it, and playback keeps going that way when it works. If it still refuses, please send a new diagnostic report: it now says which way was tried.

- **402 `COMMAND_FAILED` on every play** (free accounts: Xiaomi Redmi 13 / Indonesia, Samsung A32 / Belarus, issue #55): the same accounts play in Spotui, which sends the Connect commands from the page itself, while Myspoti relays them through OkHttp. A relayed play or transfer answered 402 is now sent once more with the page's own `fetch`; if that one is accepted, the page's commands keep going that way, and only while something plays (checked 10 s later: a command sent from the page can be acknowledged and never delivered). Both refused: the refusal steps run as before. The diagnostic logs the retry's status and whether the page's way was kept.

## 2.0.0

Myspoti 2.0 is a new app, rebuilt from the ground up: Spotify with no ads and with lossless downloads, on a free account.

- **No ads, on a free account**: the ad breaks of Spotify's own player are switched off at the source. Pick any song, skip as much as you want.
- ⬇**Lossless downloads**: songs, albums, playlists and Liked Songs in FLAC (CD or 24-bit hi-res) or small AAC . the very recording, found by its ISRC on Tidal or Qobuz, encrypted on your phone. Downloaded playlists stay in step.
- **A new engine**: faster screens, quicker skips, and playback that recovers by itself.
- **Word-by-word lyrics** from several sources, with translation and **song meanings from Genius**.
- **Official music videos**, in sync, in full screen, silent or with the clip's own sound.
- **Playlists**: create and edit them, **add songs** from a search, **collaborative playlists** with invites and who added what.
- **Smart Shuffle**, a draggable queue, crossfade, sleep timer.
- **Podcasts and audiobooks**, with their own player and downloads.
- **Spotify Codes** to share, profiles, Recents, Browse, New releases, Your recap, Jam, Android Auto.
- **7 languages**, in app updates, and a diagnostic report to send in one tap.

This release installs as **Myspoti**, next to Myspoti Beta if you have it.

A new engine, written from scratch, and a cleaner app on top of it.

- **Lossless downloads**: the offline downloads are now FLAC. Myspoti finds the same recording on a lossless service (Tidal, Qobuz or Amazon) by the track's ISRC and takes it as it is served, never re-encoded . 16-bit CD quality, **24-bit hi-res when it exists**, or AAC re-encoded on the phone to keep them small (in Settings). Tidal (and Qobuz) come through the same signed servers as SpotiFLAC Mobile's extensions, three songs at a time and three segments per song; the smallest quality takes Tidal's own AAC as it is served. A one-off verification in Settings turns them on. A track with no lossless recording anywhere is marked unavailable.
- **Sound quality, chosen at the start**: a first step after sign in picks the streaming quality (Automatic, Low 24 kbit/s, Normal 96, High 160) and the download quality (off, smallest AAC 96 kbit/s, FLAC CD, FLAC hi-res). Both stay in the new **Settings** page.
- **Connect shows your headphones**: with Bluetooth or wired headphones, their name replaces "This phone", a "This phone" row sends the sound back to the speaker, and a Bluetooth button opens the pairing settings. The quality badge opens a small page with what plays now (codec and bitrate) and the setting.
- **Downloads ask their quality** if you want ("Ask each time"): once for a whole playlist, kept for its new songs.
- **Liked Songs update at once** after a like or an unlike, without reloading the whole list.
- **No more "bop" between two songs** on the phone's speaker: the sound output stays awake across the change.
- **Downloads are encrypted**: a downloaded song only plays in Myspoti, on the phone that downloaded it. Songs downloaded before are encrypted in the background.
- **The queue of downloaded songs is the real one**: it shows what plays next, and moving, removing or skipping songs works offline.
- **Downloaded songs stay on the phone**: they are no longer reported to Spotify, so playing one never makes the Web Player start the album over it. They count in Myspoti's own Recap.
- **Downloads say when the SpotiFLAC verification is missing**, with a banner that opens it.
- **Shorter debug logs**: the copied logs keep Myspoti's own lines and crashes only.
- **Updates install in the app**: "Update" downloads the new version with a progress bar and hands it to Android's installer; no trip to GitHub. The first time, Android asks to allow installs from Myspoti.
- **Haptics work again**: buttons, likes and the debug icon vibrate.
- **Solid bottom bar** as an option in Settings, Display.
- **Settings page**: sound quality, downloads, data and battery, display and language, in one place (profile menu or Library's account menu).
- **Italian**: Myspoti's own texts are translated too.
- **Headphones unplugged or Bluetooth gone**: the music pauses instead of moving to the phone's speaker.
- **Stuck ads**: an ad that blocks the player is skipped twice, then the player reloads, so the music does not stop for good.

- **New engine**: the app now talks to Spotify through its own API (`:api`), tested against the real Web Player on every change. Screens load faster: catalog, search, playlists and library come straight from Spotify's servers, in parallel, without waiting for the hidden player.
- **Playback works again on every phone**: Spotify silently ignored play commands sent by an Android WebView. They now leave from the app itself, so songs start and the sound plays.
- **Faster start**: the home feed, your library and Liked Songs show at once after a restart, from the last visit, then refresh. The library and Liked Songs load in the background as soon as Spotify is ready.
- **The player closes into the mini player**: pulled down, it uncovers the page you were on, with the mini player and the tabs already in place (no more grey area).
- **Right music videos**: a fan upload (lyrics, sped up, audio) is no longer taken for the artist's clip, even when YouTube Music files it as official. When in doubt, no clip.
- **Home screen widget** (4x1): the current song with previous, play / pause and next.
- **Songs no longer skipped in a partly downloaded list**: some networks (VPN, private DNS) made the app think it was offline, so only the downloaded songs played (#10). Offline, a message now says how many songs of the list are downloaded.
- The **Account** row in Your Library opens your Spotify account page (#7).
- **Playback goes on with the screen off**: the app no longer leaves the foreground between two songs, so Android stops freezing it after the first song.
- **Switching accounts works**: after a logout, signing in with another account shows that account, not the previous one.
- **Sort by** in playlists and Liked Songs: title, artist, album or duration.
- **Hearts show at once** in playlists: the liked songs were only checked after a tap (a playlist in the check made Spotify refuse it). Lists at the top of the library and the home shortcuts load before you open them.
- **Setup screen** after signing in: notifications, local music, Bluetooth and unrestricted battery, each with its own button.
- **Folders in Local Files**: choose the folders shown; WhatsApp, Telegram, recordings and ringtones start hidden.
- **Lock screen and Now Bar**: play / pause in the middle (like, previous, play, next, shuffle) and a centred app icon.
- **New icon**: one green wave line, on the launcher, the launch screen and the status bar.
- **Beta and release install side by side**: betas are "Myspoti Beta", releases "Myspoti", each with its own updates.
- **Music no longer stops after a few songs**: when the player gets stuck between two songs, the next one starts by itself, and the player reloads if that is not enough.
- **Smart shuffle** in playlists and Liked Songs (tap shuffle twice): the list shuffled, with a Spotify recommendation every three songs.
- **Sort by plays in that order**: a sorted playlist plays and queues in the order shown; **date added** joins the sort options.
- **Saved in** shows your folders and the playlists' covers; a folder's menu creates a playlist inside it.
- **Home loads again by itself** after an error, with a Try again button.
- **Spotify account pages** open in the app's language when Spotify has them in it.
- **Foldables and wide screens**: the player keeps its controls on screen.
- **Spotify keeps working after its updates**: the app picks up the Web Player's new operations by itself when Spotify ships a new version.
- **No ads**: the player tells Spotify it cannot play the ad audio formats, so an ad comes with nothing to play and the next song starts within a couple of seconds. Nothing false is reported to Spotify (no ad is ever marked as heard).
- **Podcasts and audiobooks are back**: shows, episodes, chapters, **Your Episodes** in Your Library, and **playback speed** (from the song menu) for episodes.
- **New releases** in Search: what the artists you follow just released, then the latest releases.
- **Browse all** shows Spotify's real categories (pages of playlists and albums), not keyword searches.
- **Jam** in the Connect sheet: join a Jam with an invite link, share and leave. Spotify keeps starting one to Premium accounts.
- **Your recap** (profile menu): your top tracks, artists and albums over 30 days, 12 months or all time, counting Spotify, downloads and local files. It stays on the phone.
- **Spotify account** (profile menu): the account pages (plan, privacy, devices) open in the app, already signed in.
- **Song menu**: **Credits**, and **Exclude from your taste profile**.
- **More lyrics sources** (lyrics settings): Apple Music word by word, NetEase and Genius, when Spotify has no lyrics.
- **Fixes**: your top artists and tracks, the profile and new releases no longer fail when Spotify's public API limits the app; folders keep working after a rename; playlist details save reliably; the app language works on every Android version.
- **Removed for now**: crossfade, and Spotify's own music videos inside the player (YouTube clips still play).

## Since 2.0.0-beta.9

- **Word-by-word lyrics from more sources** (Apple Music timing through LyricsPlus, lrc.red, Kugou), lined up with Spotify's own, words lit whole as they are sung; a setting picks word by word or line by line.
- **Song meanings from Genius**: the light bulb opens the story of the song; underlined lines open their explanation with a long press, best-liked first, translated into your language as they arrive.
- **Music videos with their own sound**: "Sound: clip" plays the clip's audio while the song keeps playing silently on Spotify (it still counts). Clips in 1080p on Wi-Fi, fewer freezes, the full-screen button in the clip's corner, the right cover after the clip, and label uploads found when Spotify itself has the video.
- **Add songs to a playlist** from a Spotify search right under its cover, with suggestions.
- **Collaborative playlists**: invite with a link, members' faces in the header, who added each song, and collaborators can add and remove songs.
- **Share as a Spotify Code**, with the link under it.
- **Queue**: a line shows where a dragged song will land, and a song moved into or out of the queue no longer gets stuck.
- **Smart Shuffle**: suggested songs are marked and can be kept with +, and they light up when they play.
- **Shared links open the page** (playlist, album, artist, show) instead of starting it.
- **Fixed**: a crash when typing or deleting in a playlist's search while music plays, a skip when a clip went full screen, the status bar over the login page, the + of a song played from your own playlist, and lyrics hard to read on some colours.
- **A crash or a freeze now shows in the next diagnostic report.**
- **A new welcome screen** and a smoother setup.
- **Smoother player, lighter on the battery**: the hidden player page was redrawn with every frame the app drew (and kept animating its own UI underneath), and the progress bar redrew the whole player 15 times a second. The page now stays out of the app's drawing and the bar redraws only itself, as often as it actually moves. Measured on the player screen: 0 late frames instead of 86 %, about a third less CPU . and a tap on a song or "next" is heard ~150 ms sooner.
- **The player recovers from a page that fails to load**: when Spotify answered an error to a reload (seen: 504), the app stayed on it, refusing every command until restarted. The page is now loaded again, sooner first, then every minute.
- **"Next" that does nothing**: when the player page answered "ok" to a skip but stayed on the song (the sound dipped, then nothing), the song after it is now asked for by name.
- **Spotify refusing playback (402)**: after a refusal, the app now also tries taking playback to this phone first, then the list on shuffle, before telling you; the diagnostic report now says which kind of account plays and whether a refused command targeted this phone or another device.
- **Smart shuffle from the player keeps the song playing**: on a long playlist the song was often not found and a random one started; the playing song now always stays first.
- **Fast taps on "next" in the player land where they should, and the screen follows**: each tap showed the same second song (held for seconds while the page went on to the fifth), and a first skip Spotify applied late could push the player one song past the target. The screen now shows the song the taps add up to, and where the skips landed is checked and corrected.
- **A song picked just before an ad plays after the ad** instead of the old queue going on (reported with a song picked in another playlist).
- **Profile playlists without a cover of their own show their mosaic** instead of a grey square.
- **"Restart the player" in Settings says it did.**
- **Shuffle no longer flips back**: a state sent by the page before it took the tap could turn the button off again, and the list and the player then disagreed.

## 2.0.0-beta.9

- **Fast skips during an ad or a reload**: the song your taps point to plays once the ad or the reload is over, and the screen shows that same song (the sound and the screen no longer drift apart); "previous" during an ad no longer restarts the ad.
- **Ad breaks are stopped at the source**: the player page's own ad managers (audio and in-stream) are switched off from the app, and again each time an ad shows up, instead of patching the web player's own files (the way SpotX does it, done here at runtime so an update of the page cannot break it). The device also no longer tells Spotify it cannot read mp3 (`file_urls_mp3`) . the registration some free accounts were refused for (`402 COMMAND_FAILED`).
- **No more silence until a restart**: an ad mute whose unmute was lost (the page never reports the end of a break) is lifted after 75 s, the mute is only trusted once it reached the media elements, and a podcast stalling is caught like a song.
- **The login page can no longer spin for ever**: the app does not wait on the address alone any more; no signed-in token 25 s after the player page came back, and the login page is shown again so it can be tried.
- **The page rebuilds itself after a renderer crash** (the reported "the app crashed", "no sound until the player is restarted") instead of leaving a dead page behind.
- **One client identity across launches**: the client token's device id is kept, so Spotify no longer sees a new client at every start.
- **Your phone tells Spotify its own name**: the device registration now carries the phone's name (the one Android knows), so the other devices' list shows it instead of a generic one, and the registration is again exactly what the real web player sends (no ad-format difference left to single it out).
- **Every install looks like its own browser**: the browser version and the system it claims are drawn once per install instead of being the same string on every phone. A single rule could have covered every Myspoti at once; it now covers one client, like a real browser would.
- **A login that goes nowhere leaves a trail**: each sign in step reaches the log (`login step #n POST /login/v3/…`) with the status of anything Spotify refuses, instead of ending on a spinner with nothing to look at.
- **A report you can send us**: Settings → **Export a diagnostic report** writes the app's recent log (the player page, the relay, the ads, the refusals) and the device details to a file and opens the share sheet . the log needed `adb` until now, so a report of a refusal or a login that fails was impossible to hand over.
- **Covers and profile pictures that never loaded are fixed**: the profile endpoints hand out `spotify:image:…` identifiers rather than a picture's address, and the image loader was given that identifier as it was. Public playlists of a user and their profile picture now show their covers.
- **Upcoming lyrics are readable on a dark card**: they were drawn in black at 55 % of opacity, so invisible on the AMOLED card; they now follow the card's own background.
- **During an ad the screen says so** instead of leaving the previous song stuck on "buffering", and the player header keeps the playlist's own name when Spotify's label comes back empty; the artist page has its own options menu again and the separator reported missing from the profile header is back.
- **No more light band under the app**: the navigation bar was left to the system (a white strip with dark icons under an always-dark UI) . it now blends in.
- **Crossfade, for real this time**: the player had a stub that always answered "no crossfade" and the setting had been removed, so the slider testers were looking for did nothing. Settings → Playback now offers Off / 3 / 6 / 9 / 12 s: the current song fades out over its last seconds and the next one fades in . one player, one stream, so the two never overlap, and the label says so. Two independent fail-safes put the volume back, and no exit path can leave the sound down.
- **Scrolling the player no longer opens the lyrics**: any upward drag used to count as the swipe shortcut; it now takes a deliberate flick, judged on release.
- **A Connect switch no longer restarts the song**: when another device had taken playback and Myspoti takes it back, the position is remembered and restored if the page rolled back to the start.
- **The notification keeps up in the background**: the refresh loop waited for a device that had taken playback, which only a pull-back sets . so an app started in the background never refreshed it. It now runs whenever the service is up.
- **Local Files lists what other players list**: the query only took what Android's index calls music of 30 s or more, so a phone full of recordings or downloads showed "your audio files will appear here" while another player listed them (reported: 29 tracks). Everything over 20 s now counts, minus Ringtones/Notifications/Alarms/Android . 59 files listed on the test phone where 77 exist.
- **Remove a song from a playlist, and add it to another**: a playlist you can edit now offers « Remove from this playlist » in the song's own menu (with Undo), and « Add to another playlist » opens a picker of your playlists with a search field.
- **Stop all downloads**: one action cancels everything running or waiting **without deleting a single file** (« Remove all downloads » is still the separate, destructive one).
- **Updates on your terms**: a setting turns the automatic check off (it stays on by default) and « Check for updates now » is right there.
- **The mini player names your headphones**: Bluetooth icon and device name (or « Headphones » for wired) when the sound does not come from the phone.
- **Android Auto works from a cold start**: the car's tree is there at once and a browse or a play waits for the player instead of failing while it loads.
- **The player keeps its colour on AMOLED**: the tint from the cover's colour used to disappear in AMOLED mode; it is now there in both, as asked.
- **A song Spotify marks unavailable is still tried**, and if it really cannot play the app says « Not available in your region » instead of leaving a tap that does nothing.

- **Podcasts download without SpotiFLAC and play like in the stock app**: an episode now downloads with a free account . the file is the **publisher's own plain MP3** (`passthroughUrl`, resolved right before each attempt), fetched in chunks with resume, checked (type, header, size), encrypted and kept in the offline store under `episode:<id>`. Spotify exclusives (`passthrough = NONE`, Widevine-encrypted) are **refused with a clear message**, DRM is never attempted. A queue of its own, one worker, resumed at start-up.
- **Show and episode pages**: a header with the cover and its gradient, publisher/authors/narrators, rating, **Follow**, Episodes/Chapters and About tabs, newest/oldest sort, episode rows with "11 min left" and a "played" mark; the episode page has its actions (, download, share, ⋮, Play) and **"Mark as played / unplayed"**, written to the account's collection (so it follows you). An audiobook page is no longer empty: chapters plus authors and narrators.
- **A podcast player of its own**: −15 s / +15 s, speed 1 → 3×, a clock that toggles elapsed/remaining, sleep timer, no shuffle or repeat. Two causes of episodes stopping in the background are fixed: the autoplay guard paused episodes, and a resume the page ignored was never asked again.
- **The stock app's gestures**: tapping the active tab again scrolls **Home** and **Your Library** (list and grid) back to the top without reloading, tapping **Search** again focuses the field; tapping the **cover** in the player switches to an **immersive full screen** (controls folded into a strip), undone by another tap . the quick swipe to the lyrics still works.
- **Recents, as in the official app**: the entry leaves Your Library for the profile panel, under "Your recap". The page has a "Recents" header with back, **Music / Podcasts** pills, dated sections (Today, Yesterday, then the date) and rows **grouped by container** . "4 tracks played • EP • …", "9 tracks played • Playlist", "12 tracks added • Playlist" for Liked Songs (heart badge), an artist with their round picture, a Blend . 56 dp covers, a round chevron to **unfold** the container's tracks, a tap on the row to open it. The counts come from the page itself (groups, content type, "added" vs "played"), not a guess, and match the stock app's on the same account.

- **A bottom bar that looks like Spotify's**: the icons were declared bigger but a Material component clipped them to 24 dp, the tabs sat in the middle of the bar instead of spreading evenly, and the selected label could turn grey under a white icon. The bar now uses three equal tabs across the full width, 28 dp icons, 11 sp medium labels, Spotify's idle grey, and the selected tint on both icon and label . on top of the system gesture bar.
- **Signing in no longer lies**: Spotify's e-mail step sends the page back to open.spotify.com, and the app took that address for a session . so leaving it to read the mail ended on an anonymous player with nothing playable. The sign in page now stays in front until a real token exists, the short grace only counts while the app is on screen, coming back re-reads the token, and an anonymous token sends you to the sign in page instead of pretending.
- **The app presents itself like a real browser, consistently**: the user agent now carries the reduced version every desktop Chrome sends (no build number in it), the brand list follows the version the way Chromium builds it, and what is remembered per install is how far behind the WebView it sits . so the claim follows WebView updates instead of drifting.

- **Dragging a song to the edge of the queue scrolls the list**: the reorder used to work only among the visible rows; a drag near the top or bottom now scrolls the sheet (speed growing toward the edge) and the song can be moved across the whole queue.
- The log line `login=` (it only meant "the page is on a login URL") is now `session=signed-in|anonymous|login-page`, read from the token; a relayed request now carries the page's cookies and the browser's own transport headers.
- **Fewer needless reloads**: a page that misses one answer (a long render, a busy main thread) is no longer taken for a dead one . the reload waits for two silent ticks in a row, so a short hiccup does not cost a full page reload.
- **An episode stuck at its end goes on to the next one** instead of starting again from 0:00 (the stall recovery only knew songs).
- **Spotify's colours everywhere, and smoother motion**: switches, sliders, radio buttons, dialogs and spinners took the phone's wallpaper colours (or Material purple); they now use Spotify's green and greys. Covers fade in instead of popping, play/pause morphs instead of swapping, the mini player's colour cross-fades from one song to the next, the podcast player takes the cover's colour, unfolded Recents rows slide in, and the bottom bar's fade is dense enough that covers no longer show through the tab labels. The episode page's Play button now turns into Pause while it plays.

## 2.0.0-beta.8

- **SpotiFLAC**: when it is not verified (or the verification lapsed), Downloads and any download open the verification first, then the songs download; its page is full screen (Retry and Skip were hidden under the mini player); sessions follow SpotiFLAC Mobile's rules (renewed once, in their last hour, and a download refused because another one just renewed it is sent again), so many downloads at once no longer end the verification; you are told when it must be done again.
- **Automatic downloads wait for Wi-Fi**: downloaded lists keep in step only on Wi-Fi; a download you start on mobile data goes ahead with a warning.

## 2.0.0-beta.7

- **Music that keeps playing**: a frozen player page is caught and reloaded in seconds, and the song goes on where it was; no more silent songs after a skip, "previous" or an ad; play right after launch works.
- **Skips about three times faster** (~0.8 s from tap to sound instead of ~2.5 s), and much less work in the background: far fewer calls to the player page and to Spotify.
- **Ads**: an ad that gets through is silent, and ad breaks are shorter.
- **Myspoti plays on this phone again** when the Spotify app (or another device) took playback without being picked here; free accounts refused by Spotify in some countries get a fallback and a message.
- **Canvas**: the player opens straight on it, with a smooth fade when it is still loading; tap it to watch it alone. No more flashing buttons.
- **Faster artist pages and playlists**; your **liked songs by an artist** come first and open their own page; hearts are right on long lists.
- **Smart shuffle** keeps the song going, adds songs to every playlist and has its own icon.
- **New**: followers and following on profiles, episodes in playlists, unavailable songs greyed out, fast scrollbar, share as image (Instagram story), swipe up for the lyrics, foldable-friendly player.
- **Settings**: autoplay, accent colour, screen rotation.
- **New languages**: German, Spanish, Portuguese and Greek.
- **GrapheneOS**: the player loads with "secure app spawning" on.
- **GitHub Sponsors**: support Myspoti on GitHub Sponsors too, next to Ko-fi.

- **Notification icon**: the media notification (status bar, Samsung Now Bar) showed the engine's generic two-note icon; the app now ships its wave mark under the same resource name, so it replaces it.
- **Silent media is paused by the WebView**: Chromium pauses a hidden page's media that starts (new song, restart, seek) while muted or at volume 0. Skip fades went down to 0 and ads were muted with `muted`, so "previous" mid-song and the song after an ad stayed paused. Fades now stop at a tiny level and ads are silenced with an unheard element volume (0.001), never `muted`.
- **Fades are local**: they move the media element's volume, no longer the Spotify Connect volume (a network command, refused on some accounts, which could leave the sound at 0). The volume guard checks the element too.
- **Playback supervisor**: every 2 s the page's media element is read (`media.state`). A song the page says it plays here while the element stands still for 6 s is nudged (seek where it was), then the page is reloaded. A page that answers neither that read nor a ping is reloaded at once (a few seconds instead of a 20 s call timeout).
- **Reloads resume**: any reload (ours, the WebView's, a renderer restart) remembers the song that played and its position; once the new page is up it is resumed or played again there, checked and retried up to 3 times (a new page says ready before Spotify Connect knows its device: "No such device").
- **Commands while the page loads**: calls during a reload fail at once instead of timing out; play / pause / skip wait up to 30 s for the page; playback commands refused with "No such device" are sent again.
- **Pull back from another device**: the active device is read fresh before each transport command (after a cold start the app did not know another device had playback); the pull is bounded to 6 s, and a pull that hangs (a device that went away) reloads the page, which then claims playback itself. A pause never pulls playback back.
- **Previous refused** by the page: the song restarts, or the one before plays.
- **Ad breaks are shorter**: an ad the page "plays" without a file refuses every skip, so the page is reloaded after 1 s instead of after two refused skips (~4 s less silence per ad break).
- **Skip latency** (tap to sound, measured on the phone with `tools/skip_latency.py`): median 2.5 s → 0.8 s.
  - The next song is preloaded 2 s into each song (`player.preloadNext`, the page's own `_preloadUpcomingTrack`, which it otherwise runs only 10 s before the end): its file, first segment and manifest are cached.
  - The first "next" tap is sent at once; only taps that follow within 350 ms are gathered into one jump (the first one used to wait 350 ms).
  - The skip fade is 3 short steps without a read before them (~0.2 s → ~0.07 s).
  - The hidden page is parked on the settings page (`/preferences`, ~260 nodes): on the home page each song change redrew ~7000 nodes and ~190 images and held the main thread ~1 s. A real Web Player page, so that any reload still boots the player; the host's own reloads load the player's URL.
- **Debug builds**: `tools/playback_test.py` drives the phone through 14 playback scenarios (debug-only `TestControlReceiver`), and track-playback responses carrying an ad are kept in `cache/ad-samples`.
- **GitHub Sponsors**: support Myspoti on GitHub Sponsors too, next to Ko-fi (About, Support Myspoti); the About sheet opens in full.
- **Long playlists open and scroll faster**: the list is filtered and sorted again only when the search, the sort or a like changes (not at every recomposition), and rows keep their identity across sorts and filters.
- **Notification and lock screen no longer churn**: only a real change (song, play/pause, buffering, heart, shuffle) reaches the media session and the notification; the position is extrapolated by the system in between.
- **Skips a little faster and less work while music plays**: a fade is one call to the page instead of three (the ramp runs in the page while the command is on its way), the volume check comes with the media read instead of polling every 6 s, and the watcher looks every 4 s instead of 2 s when nothing plays.
- **Hearts (liked states) are asked once**: a page and its prefetch share the same request, and what Spotify confirmed less than a minute ago is not asked again (opening a playlist asked the whole list twice, then again for each page of tracks).
- **Far fewer calls to the player page**: "ready" is announced once per page load (twice meant every listener of it ran twice: state, token, quality, volume), the web token is fetched once and shared, and the Connect device list is read at most every 6 s in the page instead of every 2 s.
- **Myspoti's icon in the notification** and in Samsung's Now Bar, instead of a generic music note.
- **Ads that get through are silent**: they are muted on the page itself, no longer through a Spotify Connect volume command that some accounts refuse (the ad was heard). The song after the ad no longer stays paused.
- **Previous no longer pauses**: "previous" in the middle of a song restarts it and keeps playing (the skip fade left the sound at zero, and Android's WebView pauses silent media in the background).
- **Music comes back after a page reload**: when the player page reloads (frozen page, low memory, WebView restart) the song goes on where it was instead of staying paused; a frozen page is caught in a few seconds.
- **A song that stops being heard is restarted**: the app checks that the music really plays, not only what the page says.
- **Play right after launch works**: taps made while the player loads are sent once it is ready.
- **Shorter silence on ad breaks** (free accounts): about 4 s less.
- **Skips are about three times faster**: the next song is heard ~0.8 s after the tap instead of ~2.5 s (the next song is loaded ahead, the first tap is sent at once, a shorter fade, and the hidden Spotify page no longer redraws its home screen at every song).
- **Cover back to its full size** in the player.
- **Myspoti's buttons play on this phone again** when another device (the Spotify app on the same account, for instance) took playback without being picked in Myspoti: the music comes back here first, instead of driving that device (where skips, previous and volume were refused).
- **Faster artist pages and playlists**: an artist seen in the last minutes opens at once (and its releases page too), the discography and a playlist's first songs are asked for together with the page, and your liked songs load once per session instead of on every artist page.
- **Your liked songs by an artist** come first on its page, above the popular tracks, and open their own page (as in Spotify), where play and shuffle play only them.
- **Hearts right on long lists**: liked songs of a long playlist (or of an artist's liked songs) no longer show without their heart; the check goes by batches of 50, and an incomplete answer is never kept as "not liked".
- **New languages**: German, Spanish, Portuguese and Greek, on every screen.
- **Music no longer stops for a minute**: a Web Player page that stops answering is reloaded at once, and playback goes on.
- **No more silent songs**: the sound comes back by itself if a skip or a muted ad left it at zero; after a skip it comes back as soon as the next song is there.
- **Smart shuffle** goes on from where the song is (no restart), adds songs to every playlist, and has its own icon in the player.
- **Free accounts refused by Spotify** (some countries): the list plays from its start instead, and a message explains why.
- **GrapheneOS**: the player loads with "secure app spawning" on.
- **Followers and following** lists on profiles; **your liked songs** on artist pages; **episodes** in playlists; unavailable songs greyed out.
- **Fast scrollbar** on long playlists and the library.
- **Share as image** (Instagram story and more); swipe up on the cover for the lyrics; player fits foldables and wide screens.
- **Settings**: autoplay on or off, accent colour, screen rotation (portrait, automatic, landscape).
- **Canvas**: loaded while the mini player shows, so the player opens straight on it; when it is still loading, it fades in smoothly over the cover. Tap it to watch it alone (the player hides), tap again to bring the player back; it is a little darker under the player so the text reads. Its previous / next buttons no longer appear.

## 2.0.0-beta.6

- **Fewer ads abroad**: ads from other countries' ad servers are blocked, sponsored playlists and promotion shelves are hidden; ads are recognised even when they look like songs; an ad that still gets through is muted and skipped.
- **Steadier player**: play, pause and skips go one at a time (fast taps no longer jam it), and a song that did not start is asked again.
- **No more "pop" between songs**: a very short fade on every skip.
- **Smart shuffle from the player**: tap shuffle twice on a playlist or Liked Songs.
- **Remote control**: with another device playing, the notification and the slider keep up.
- **Sleep timer "end of track"** works with episodes, local files and repeat one; artist pages load the whole discography.
- **Artist discography** (Releases) shows albums and singles again.
- **Long names fit**: long playlist names and artist mixes no longer push the layout; big titles shrink to fit, cards in a row keep the same height.
- **A pause stays a pause**, even right at the end of a song.
- **Downloads are safe**: a damaged download list no longer deletes your downloaded songs.
- **Changes Spotify refuses are undone on screen** (likes, playlist visibility), with a message.
- **Search** keeps your query when you come back, and says when it is loading, empty or failed (with Try again). Artist and profile pages can be reloaded too.
- **Jam**: join with a copied link; sharing an episode works.
- **Logout** stops everything (local songs, video, notification); the data saver applies from launch.
- Player buttons are named for TalkBack.

- **Ads in other countries**: Google's ad servers (audio and video ads), the ad event tracker and Spotify's ad endpoints (`/ads/`, `/ad-logic/` on spclient) are refused. An ad that plays anyway is muted at once and skipped after 1.5 s; if the page holds on to it after one reload, it stays muted until it ends. The volume comes back after the ad, and after a restart if the app was closed during one.
- **Ad blocking stays discreet**: only ad media and third-party ad servers are refused; Spotify's own ad endpoints (ad config, ad events, sponsored recommendations) are left alone, so the client looks like any other. Sponsored content is dropped from the screens instead.
- **Transport commands** (play, pause, next, previous, skip to) run one at a time and only the newest counts; a play is checked against the page's state and sent once more when it did not take (the old song kept playing).
- **Fades**: every skip or play lowers the sound over ~0.1 s and brings it back once the next song plays (always within 4 s): the "pop" heard in the phone's speaker is gone. Ads and user volume changes are taken into account.
- **Smart shuffle in the player**: the shuffle button goes off → shuffle → smart shuffle on playlists and Liked Songs; the smart mix is shared with the playlist page.
- **Remote control (#40)**: while another device plays, the state is read every 3 s.
- **Sleep timer "end of track"**: based on the media uri and the clock, so episodes, local files and repeat one stop too.
- **Artist pages** load every page of the discography (up to 300 releases).
- **Ads, continued**: an ad is recognised by its metadata too (`is_advertisement`, `ad_id`, advertiser), not only by a `spotify:ad:` uri. Home promotion shelves and sponsored cards are dropped. Sponsored recommendations and the page's ad/audience trackers (Google Tag Manager, Google Analytics, Scorecard Research, Fastly Insights) are blocked.
- **Artist discography**: the Releases page filtered on lowercase kinds while Spotify sends "ALBUM", "SINGLE"…, so it stayed empty; it also opens by artist id now, and kinds are shown translated.
- **Long names**: every line-limited text ends with "…"; home cards keep two subtitle lines so a row never jumps; shortcut tiles, category and discover grids get a fixed text height; playlist, album, artist and profile titles shrink to fit two lines (`FitText`) before being cut.
- **Pause**: a pause you ask for no longer expires; the stall watchdog never restarts playback after it, even when paused in the last seconds of a song.
- **Download index**: an index that cannot be read fully is never used to delete files. The last good copy (`index.json.bak`) is used, the damaged one is kept aside (`index.corrupt-*.json`), and no file is deleted.
- **Spotify writes**: a write (add to playlist, follow…) is never sent twice when its answer is lost; a GraphQL error on a write is a failure, not a success. Likes, library saves and playlist visibility go one at a time and come back to the real state when Spotify refuses, with a message.
- **Search**: query and chip kept when coming back from a result; loading, no results and failure are shown apart, with Try again. Artist and profile pages show an error with Try again instead of an empty page.
- **Player**: share sends the episode link for episodes; play, pause, next, previous, shuffle, close and devices have names for TalkBack.
- **Jam**: "Join with a copied link"; a phone without the QR scanner gets a message instead of nothing.
- **Logout** stops local playback, the music video and the notification, pauses Spotify and drops the cached pages.
- **Data saver**: on mobile data with the saver on, the Spotify page is not loaded at launch.
- **Music video** pauses with its lookups when the app leaves the screen.
- The account token is only ever sent to Spotify hosts.
- CI also runs the API tests.

## 2.0.0-beta.5

- **Encrypted downloads**: downloaded songs only play in Myspoti, on your phone.
- **Offline queue**: the queue of downloaded songs shows what really plays next, and can be edited.
- **Downloaded songs are no longer reported to Spotify**: no more album starting over a downloaded song.
- **In-app updates**: download and install without leaving the app.
- **Jam QR scan** no longer crashes; a banner tells when downloads need the SpotiFLAC verification.
- **Your playlists, edited in the app**: name, description, cover (from your photos), public, private or collaborative, delete.
- **Profiles**: search people, open a profile (followers, public playlists), follow; a playlist's owner opens theirs.
- **More from Spotify**: "Don't play this artist", save episodes, search suggestions, "More like this" under albums, library sorted by recents or recently added, pin and move items into folders.
- **Sort in both directions** (tap the chosen sort again), remembered for each playlist.
- **Fixes**: AMOLED black everywhere, lists no longer end under the mini player, full-screen music videos show, the Spotify account page stays under the status bar, "Saved in" confirms each change, fast skips no longer jam the player, no white screen on phones in light mode.
- **Security and reliability fixes** (Android Auto, library pages, logout, links, video lookups).

- **Downloads are encrypted**: a downloaded song only plays in Myspoti, on the phone that downloaded it. Songs downloaded before are encrypted in the background.
- **The queue of downloaded songs is the real one**: it shows what plays next; moving, removing or skipping songs works offline.
- **Downloaded songs stay on the phone**: they are no longer reported to Spotify, so playing one never makes the Web Player start the album over it. They count in Myspoti's own Recap.
- **Downloads say when the SpotiFLAC verification is missing**, with a banner that opens it.
- **Updates install in the app**, with a progress bar; the update picks this release's own APK and keeps Android's install confirmation.
- **Jam QR scan no longer crashes** (the scanner's library lost its constructors in release builds).
- **Shorter debug logs**: the copied logs keep Myspoti's own lines and crashes only; release (non-beta) builds drop debug logs entirely.
- **Security**: the artwork provider only serves Spotify CDN images over https (another app could read Myspoti's private files through it); only Android Auto, Assistant, System UI, car and watch apps may browse the media library; Spotify links must be real Spotify hosts; logout also clears the listen history, the download sessions and the Web Player storage.
- **Reliability**: Android Auto's Liked Songs no longer come back empty; library and playlist pages no longer repeat rows; a bridge timeout is reported as an error, not a silent cancel; the newest player state is kept when the app is busy; the SpotiFLAC verification survives a rotation; the Web Player bundles are not downloaded again on every start; disk work left the main thread.
- **Shuffle-play without a list** queues the shuffled songs (up to 50).
- **Music videos** are only looked up when the video is on or the player is showing.
- **Links** open once (not again on rotation) and www./play.spotify.com links work.
- **Playlist menu** (⋯ on a playlist page): edit details (name, description, cover picked from the phone, square JPEG under 256 KB, or removed), who can see it (public, private, collaborative: the Web Player's base permission), delete with confirmation; on someone else's playlist, their profile.
- **Profiles**: a Profiles chip in search, a profile page (picture, followers, following, public playlists, Follow / Following), the owner line of a playlist opens it, "View profile" in the account menus.
- **Song menu**: "Don't play this artist" (Spotify's artist ban) and, for episodes, add to or remove from Your Episodes.
- **Search**: Spotify's suggestions while typing; clearing recent searches clears Spotify's list too.
- **Albums**: "More like this" under the tracks.
- **Your Library**: a ⋯ on each row to pin or unpin, move a playlist or folder into a folder (or back to the top), delete a folder; sorts by Recents and Recently added; items pinned on Spotify stay on top.
- **Playlist sort**: ascending or descending (pick the chosen sort again), remembered per playlist across restarts (#16).
- **AMOLED**: song rows, the library and several pages used fixed greys; they follow the theme.
- **Bottom of lists**: the last rows scroll above the mini player, the tabs and the system navigation bar.
- **Full-screen music video**: it was never drawn; it now fills the screen in landscape with its controls.
- **Spotify account page**: kept out from under the status and navigation bars.
- **"Saved in"**: a message after each add or removal, and a Done button.
- **Skipping fast**: taps on next in a row become one jump in the queue instead of a burst of commands.
- **Light-mode phones**: the app stays dark, so an empty or failed page (like Podcasts, #36) no longer shows white.
- **API**: playlist access (base permission) and cover upload, checked live; "Hide song" is not available in the Web Player (it reports it cannot ban), so it is not offered.

## 1.1.1 (Legacy Myspoti)

- **Data saver** (profile menu): on mobile data Myspoti uses no data at all. Only downloaded songs and Local Files play, downloads wait for Wi-Fi, and the Spotify player comes back on its own on Wi-Fi.
- **Find in a list**: search inside Liked Songs, a playlist or Local Files (title, artist or album).
- **Your Library**: moving a playlist (hold, then drag) works, in the list and in the grid; the drag stopped as soon as it started.
- **Settings** open in full, so the list scrolls without moving the sheet.

## 1.1.0

- **Downloads**: download a song (from its menu), an album, a playlist or Liked Songs, and listen without a connection, from **Downloaded** in Your Library or from the album or playlist page.
  - The audio comes from YouTube Music, as YouTube serves it (no re-encoding). Each song is checked against the original recording; when none matches, the song is marked as not downloadable instead of saving the wrong one.
  - Files stay inside Myspoti. A downloaded album or playlist stays in step: songs added to it are downloaded, songs that left it (a renewed Blend, a removed song) are deleted, unless another downloaded list or your own download keeps them.
  - Once a list is downloaded, its button becomes a bin. In Downloaded, swipe a song from right to left to remove it, or remove everything from the profile menu.
- **Folders**: Your Library shows your Spotify folders and opens them level by level. The + at the top creates a playlist, a folder (a real Spotify folder) or a playlist on this device; a folder can be renamed.
- **Sort and reorder Your Library**: sort by custom order, alphabetical or creator; hold a playlist, then drag it to move it (kept on this phone). Liked Songs, Local Files and Downloaded stay on top.
- **Local files in playlists**: the + of a song in Local Files adds it to a playlist on this device, or to one of your Spotify playlists, under **Added on this device** (Spotify can't receive phone files, so they stay on the phone).
- **The + of a song**: the first tap saves it in Liked Songs; tapping the green check then opens **Saved in** to add it to your playlists. Saved in only lists the playlists you can change, and says so when Spotify refuses a change.
- **Player**: pull it down from the top to close it, like the back button.
- **Go to song radio** in every song's menu (player, search, playlists…).
- **Music videos**: a title with an apostrophe ("J'SAVAIS") no longer gets the clip of another song; instrumental uploads are skipped.
- **Home** in the bottom bar always opens Home.
- **Search**: playlists in the results, and filters for songs, artists, albums and playlists.
- **Podcasts and audiobooks are hidden for now**; they will come back in a later version.
- **Artist pages**: the whole discography, not only the releases Spotify highlights.
- **Language**: French on a French phone, English on any other, with no more mixed languages. **App language** in the profile menu picks another one (Spotify's labels are translated, Myspoti's own texts stay in English).
- **Steadier and lighter player**: the hidden Spotify player stays on a tested version kept on the phone, so a Spotify website update can no longer break the app overnight, and it no longer loads covers, Canvas loops and fonts nobody sees (about half the memory and a quarter of the requests at startup).
- **Restart the player** in the profile menu, for when the music stops responding.
- **Battery saver**: Myspoti's own saver is independent of Android's (which already lowers the screen rate) and only follows its switch. The AMOLED theme is its own choice too, and returning to the app no longer looks up a music video for nothing.
- **Crossfade**: no background work when it is off, and the setting is kept when the player reloads.
- **About** in the profile menu: the version, the [Discord server](https://discord.gg/BkXrRARCMf) and the source code.
- **Support Myspoti**: Myspoti is free and has no ads; you can now support it on Ko-fi from the profile menu or About. A short reminder appears a day after installing this version, then every 2 weeks; "No thanks" closes it, and nothing is locked behind a donation.
- New versions are checked every 3 hours instead of once a day.
- Your Library still opens Local Files and Downloaded without a connection, and the notification shows the cover of local and downloaded songs.

## 1.0.4

- **Local Files**: a folder in Your Library, right under Liked Songs, with the music stored on your phone. It plays in the app like the rest (player, mini player, notification, lock screen, headset buttons).
- **Spotify Connect**: the notification now follows track changes on the other device; it could stay on the previous song.
- Fewer updates from the player while it plays on another device (less CPU and battery).
- No like button on local files.
- One more Spotify ad server blocked.
- The update window shows what's new.

## 1.0.3

- **Spotify Connect**: music no longer jumps back to the phone or stops by itself.
  - Playing from Liked Songs goes to the device that is actually playing.
  - Swiping the app away no longer pauses a Connect device.
  - A Connect session closed by the system no longer pulls playback back to the phone.
- **Crossfade** (Settings, 0 12 s): the end of a track fades out and the next one fades in.
- **Background playback**: Myspoti asks once to lift battery optimization, so music and Connect keep going with the screen off. Also in Settings.
- **Android Auto** works again: Liked Songs, playlists, albums, artists, search and voice play.
- **Android 10 and 11** are supported.
- The update window matches the app's style.

## 1.0.2

- New welcome screen before signing in, and a new crash screen.
- Every screen follows the phone's language (official labels in 73 languages, English and French for Myspoti's own texts).
- New icons, new notification icon, older screens removed.

## 1.0.1

- **Spotify Connect**: the notification keeps following the other device with the screen off.
- Reopening the app no longer moves playback back to the phone.

## 1.0.0

- First release: Spotify with a free account and no ads, native interface, synced lyrics, official music videos, Spotify Connect.
## Myspoti . historical unreleased notes


- **Skip intent**: next / previous / "skip to" made while the page cannot take them (an ad is current: "The operation is not allowed"; a reload: "local player is disabled", "not ready") move an intent instead of reaching the page; the screen shows that song, waiting. Whatever recovers playback (the ad recovery, any reload, the end of the ad) plays the intent, not the song after the last state seen; skips made meanwhile move it and the newest wins. A plain next is remembered too: if the page goes into an ad break instead, that song is asked for again after it. "Previous" refused during an ad is held, never turned into a seek (which restarted the ad).
- **Ad breaks**: the watcher wakes as soon as an ad starts (its recovery starts after 1 s, no longer up to a 2 s tick later).
- **Tests**: `tools/playback_test.py` fakes an ad in the page (`ad_taps`, `ad_previous`) and reloads it under taps (`reload_taps`), and checks that the app's media session shows the song that plays.
