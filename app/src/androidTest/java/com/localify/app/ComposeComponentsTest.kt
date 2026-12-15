package com.localify.app

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.localify.app.core.design.LocalifyTheme
import com.localify.app.core.design.components.EmptyState
import com.localify.app.core.design.components.TrackAction
import com.localify.app.core.design.components.TrackRow
import com.localify.app.domain.lyrics.LrcParser
import com.localify.app.domain.model.Track
import com.localify.app.feature.player.LyricsPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UI test komponen murni (tanpa Hilt): baris lagu, panel lirik, empty state. */
@RunWith(AndroidJUnit4::class)
class ComposeComponentsTest {
    @get:Rule val rule = createComposeRule()

    private val track = Track("1", "Judul", "Artis", "Album", "content://1", 1_000L, false)

    @Test fun trackRow_showsTitleAndSubtitle() {
        rule.setContent { LocalifyTheme { TrackRow(track) } }
        rule.onNodeWithText("Judul").assertIsDisplayed()
        rule.onNodeWithText("Artis • Album").assertIsDisplayed()
    }

    @Test fun trackRow_missingTrack_showsUnavailable() {
        rule.setContent { LocalifyTheme { TrackRow(track.copy(isMissing = true)) } }
        rule.onNodeWithText("File tidak tersedia").assertIsDisplayed()
    }

    @Test fun trackRow_favoriteToggle_invokesCallback() {
        var toggled = 0
        rule.setContent { LocalifyTheme { TrackRow(track, onToggleFavorite = { toggled++ }) } }
        rule.onNodeWithContentDescription("Tambah ke favorit").performClick()
        assertEquals(1, toggled)
    }

    @Test fun trackRow_overflowMenu_runsChosenAction() {
        var queued = false
        rule.setContent {
            LocalifyTheme { TrackRow(track, actions = listOf(TrackAction("Tambah ke antrean") { queued = true })) }
        }
        rule.onNodeWithContentDescription("Opsi lagu").performClick()
        rule.onNodeWithText("Tambah ke antrean").performClick()
        assertTrue(queued)
    }

    @Test fun lyricsPanel_withoutLyrics_offersManualImport() {
        var imported = false
        rule.setContent { LocalifyTheme { LyricsPanel(null, 0L, false, {}, { imported = true }) } }
        rule.onNodeWithText("Lirik tidak ditemukan").assertIsDisplayed()
        rule.onNodeWithText("Pilih file LRC").performClick()
        assertTrue(imported)
    }

    @Test fun lyricsPanel_importFailed_showsError() {
        rule.setContent { LocalifyTheme { LyricsPanel(null, 0L, true, {}, {}) } }
        rule.onNodeWithText("File LRC tidak valid atau terlalu besar.").assertIsDisplayed()
    }

    @Test fun lyricsPanel_syncedLine_click_seeksToLineTime() {
        var seekedTo = -1L
        val doc = LrcParser.parse("[00:10.00]Satu\n[00:20.00]Dua")
        rule.setContent { LocalifyTheme { LyricsPanel(doc, 0L, false, { seekedTo = it }, {}) } }
        rule.onNodeWithText("Dua").performClick()
        assertEquals(20_000L, seekedTo)
    }

    @Test fun emptyState_showsTitleAndMessage() {
        rule.setContent { LocalifyTheme { EmptyState(Icons.Default.LibraryMusic, "Belum ada musik", "Tambahkan folder.") } }
        rule.onNodeWithText("Belum ada musik").assertIsDisplayed()
        rule.onNodeWithText("Tambahkan folder.").assertIsDisplayed()
    }
}
