package dev.psysonic.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvNowBarTest {

  private val song = TvSong("s1", "Song", "Band", "Album", "a1", null, 200.0, "mp3")
  private val texts = TvNowTexts("Back", "Pause", "Resume", "Next") { action, device -> "$action on $device" }

  @Test
  fun nothingLoadedAndNothingElsewhereShowsNoBar() {
    assertNull(tvNowBarOf(null, playing = false, TvPlayOn()))
  }

  @Test
  fun theTvsOwnSongShowsWithItsRealState() {
    assertEquals(TvNowBar.Here("Song", "Band", playing = false), tvNowBarOf(song, playing = false, TvPlayOn()))
    assertEquals(TvNowBar.Here("Song", "Band", playing = true), tvNowBarOf(song, playing = true, TvPlayOn()))
  }

  @Test
  fun anotherDevicePlayingComesBeforeTheTvsPausedLeftover() {
    val playOn = TvPlayOn(activeName = "Phone", remote = TvPlayOnRemote("Other song", "Other band", playing = true))
    assertEquals(TvNowBar.Elsewhere("Phone", "Other song", playing = true), tvNowBarOf(song, playing = false, playOn))
  }

  @Test
  fun anotherDeviceWithoutAStateYetStillShowsWhereItPlays() {
    assertEquals(TvNowBar.Elsewhere("Phone", "", playing = false), tvNowBarOf(null, playing = false, TvPlayOn(activeName = "Phone")))
  }

  @Test
  fun theToggleSaysWhatAPressDoes() {
    assertEquals("Pause", tvNowLabel(TvNowBar.Here("Song", "Band", playing = true), TvNowAction.Toggle, texts))
    assertEquals("Resume", tvNowLabel(TvNowBar.Here("Song", "Band", playing = false), TvNowAction.Toggle, texts))
    assertEquals("Back", tvNowLabel(TvNowBar.Here("Song", "Band", playing = true), TvNowAction.Previous, texts))
  }

  @Test
  fun buttonsForAnotherDeviceNameTheDevice() {
    val bar = TvNowBar.Elsewhere("Phone", "Song", playing = true)
    assertEquals("Pause on Phone", tvNowLabel(bar, TvNowAction.Toggle, texts))
    assertEquals("Next on Phone", tvNowLabel(bar, TvNowAction.Next, texts))
  }

  @Test
  fun theLineSaysWhatAndWhere() {
    val playingOn = { name: String -> "Playing on $name" }
    assertEquals("Song · Band", tvNowLine(TvNowBar.Here("Song", "Band", playing = true), playingOn))
    assertEquals("Song", tvNowLine(TvNowBar.Here("Song", "", playing = true), playingOn))
    assertEquals("Playing on Phone · Song", tvNowLine(TvNowBar.Elsewhere("Phone", "Song", playing = true), playingOn))
    assertEquals("Playing on Phone", tvNowLine(TvNowBar.Elsewhere("Phone", "", playing = false), playingOn))
  }

  @Test
  fun theHubActionsAreTheProtocolsCommands() {
    assertEquals(listOf("prev", "toggle", "next"), TvNowAction.entries.map { it.hub })
  }
}
