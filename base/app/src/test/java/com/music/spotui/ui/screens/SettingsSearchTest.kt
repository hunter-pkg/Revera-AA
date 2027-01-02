package com.music.spotui.ui.screens

import com.music.spotui.ui.immersive.pages.SettingsPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {
    @Test fun wordsMatchWithoutCaseOrAccents() {
        assertTrue(SettingsSearch.matches("ecran", "Garder l'écran allumé", ""))
        assertTrue(SettingsSearch.matches("image  IMAGE", "Image dans l'image", "Quitter l'app"))
        assertTrue(SettingsSearch.matches("pip window", "Picture-in-picture", "keeps it in a small window, pip"))
        assertFalse(SettingsSearch.matches("lyrics video", "Music videos", "Clips in the player"))
        assertFalse(SettingsSearch.matches("   ", "Anything", ""))
    }

    @Test fun titlesComeFirstAndOnce() {
        val text = mapOf(1 to "Lyrics", 2 to "Shows the words", 3 to "Video", 4 to "No lyrics while a video plays", 5 to "Lyrics")
        val entries = listOf(SettingsEntry(3, 4, "Display"), SettingsEntry(1, 2, "Lyrics"), SettingsEntry(5, 0, "Root"))
        val hits = SettingsSearch.search(entries, "lyrics") { text.getValue(it) }
        assertEquals(listOf(1, 3), hits.map { it.title })
    }

    @Test fun everyPlaceIsReachable() {
        val pages = SettingsPage.entries.map { it.name }.toSet()
        assertTrue(SettingsSearch.immersive.all { it.place in pages })
        assertTrue(SettingsSearch.classic.all {
            it.place in setOf("transitions", "wallpaper", "themes", SUB_NORMALIZE_VOLUME) || it.place.toIntOrNull() in 0..7
        })
    }

    @Test fun normalizeVolumeSearchOpensItsOwnPageInBothLooks() {
        val title = app.myspoti.engine.R.string.settings_normalize_volume_title
        assertEquals(SettingsPage.NormalizeVolume.name, SettingsSearch.immersive.single { it.title == title }.place)
        assertEquals(SUB_NORMALIZE_VOLUME, SettingsSearch.classic.single { it.title == title }.place)
    }

    @Test fun musicDuringCallsIsIndexedUnderPlaybackInBothLooks() {
        val title = app.myspoti.engine.R.string.music_during_calls_title
        val detail = app.myspoti.engine.R.string.music_during_calls_detail
        val immersive = SettingsSearch.immersive.single { it.title == title }
        val classic = SettingsSearch.classic.single { it.title == title }
        assertEquals(detail, immersive.detail)
        assertEquals(detail, classic.detail)
        assertEquals("Playback", immersive.place)
        assertEquals("0", classic.place)
    }

    @Test fun immediatePreviousIsIndexedUnderPlaybackInBothLooks() {
        val title = app.myspoti.engine.R.string.settings_immediate_previous_title
        val detail = app.myspoti.engine.R.string.settings_immediate_previous_detail
        val immersive = SettingsSearch.immersive.single { it.title == title }
        val classic = SettingsSearch.classic.single { it.title == title }
        assertEquals(detail, immersive.detail)
        assertEquals(detail, classic.detail)
        assertEquals("Playback", immersive.place)
        assertEquals("0", classic.place)
    }

    /** The listen sync and the passing to another device sit with the music account, the library rows on their own. */
    @Test fun rowsSitWithWhatTheyAreAbout() {
        fun place(list: List<SettingsEntry>, title: Int) = list.first { it.title == title }.place
        assertEquals("Accounts", place(SettingsSearch.immersive, app.myspoti.engine.R.string.settings_connect_mirror_title))
        assertEquals("Accounts", place(SettingsSearch.immersive, app.myspoti.engine.R.string.pass_send))
        assertEquals("Library", place(SettingsSearch.immersive, app.myspoti.engine.R.string.hidden_songs_title))
        assertEquals("6", place(SettingsSearch.classic, app.myspoti.engine.R.string.settings_connect_mirror_title))
        assertEquals("6", place(SettingsSearch.classic, app.myspoti.engine.R.string.pass_receive))
        assertEquals("7", place(SettingsSearch.classic, app.myspoti.engine.R.string.live_radio_settings_title))
    }
}
