package dev.psysonic.player

import dev.psysonic.player.TvRules.AfterFailure
import dev.psysonic.player.TvRules.Toggle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvRulesTest {

  @Test
  fun aFailedSongMovesOnToTheNext() {
    assertEquals(AfterFailure.SkipToNext, TvRules.afterFailure(failuresInRow = 1, hasNext = true))
  }

  @Test
  fun theLastSongFailingStopsTheQueue() {
    assertEquals(AfterFailure.Stop, TvRules.afterFailure(failuresInRow = 1, hasNext = false))
  }

  @Test
  fun aDeadNetworkStopsAfterAFewSongs() {
    assertEquals(AfterFailure.SkipToNext, TvRules.afterFailure(TvRules.MAX_FAILURES_IN_ROW - 1, hasNext = true))
    assertEquals(AfterFailure.Stop, TvRules.afterFailure(TvRules.MAX_FAILURES_IN_ROW, hasNext = true))
  }

  @Test
  fun playAfterAFailedSongStartsItAnew() {
    assertEquals(Toggle.Restart, TvRules.toggle(playing = false, needsStart = true))
  }

  @Test
  fun plainPauseAndResume() {
    assertEquals(Toggle.Pause, TvRules.toggle(playing = true, needsStart = false))
    assertEquals(Toggle.Pause, TvRules.toggle(playing = true, needsStart = true))
    assertEquals(Toggle.Resume, TvRules.toggle(playing = false, needsStart = false))
  }

  // ── Radio and the media session.

  @Test
  fun aPlayingStationHoldsTheSession() {
    assertEquals(TvRules.Session.ShowStation, TvRules.session(radioOn = true, queuePlaying = false))
  }

  @Test
  fun aStoppedStationHandsBackToTheQueueOrPauses() {
    assertEquals(TvRules.Session.ShowSong, TvRules.session(radioOn = false, queuePlaying = true))
    assertEquals(TvRules.Session.Paused, TvRules.session(radioOn = false, queuePlaying = false))
  }

  @Test
  fun theRemotesPauseStopsTheStation() {
    assertEquals(TvRules.Command.StopRadio, TvRules.command("pause", radioOn = true))
    assertEquals(TvRules.Command.StopRadio, TvRules.command("stop", radioOn = true))
    assertEquals(TvRules.Command.Ignore, TvRules.command("next", radioOn = true))
    assertEquals(TvRules.Command.Queue, TvRules.command("pause", radioOn = false))
  }

  @Test
  fun theRemotesPlayPauseKeyStopsTheStationNotTheOldQueue() {
    assertEquals(TvRules.Command.StopRadio, TvRules.command("toggle", radioOn = true))
    assertEquals(TvRules.Command.Ignore, TvRules.command("forward", radioOn = true))
    assertEquals(TvRules.Command.Queue, TvRules.command("toggle", radioOn = false))
  }

  // ── Removing a server.

  @Test
  fun removingTheQueuesServerStopsIt() {
    assertTrue(TvRules.removalStopsQueue("a", queueServerId = "a", songServerIds = listOf(null, null)))
  }

  @Test
  fun aSongOfTheRemovedServerMixedInStopsIt() {
    assertTrue(TvRules.removalStopsQueue("b", queueServerId = "a", songServerIds = listOf(null, "b")))
  }

  @Test
  fun anotherServerLeavesTheQueuePlaying() {
    assertFalse(TvRules.removalStopsQueue("c", queueServerId = "a", songServerIds = listOf(null, "b")))
  }

  // ── The queue another device left on the server.

  private fun adopts(
    savedHere: Boolean = false,
    finished: Boolean = false,
    ownQueueEmpty: Boolean = false,
    ownServerId: String? = "a",
    playing: Boolean = false,
  ) = TvRules.adoptsServerQueue(playing, savedHere, finished, ownQueueEmpty, ownServerId, serverId = "a")

  @Test
  fun thePhonesQueueIsTakenWhenNothingPlays() {
    assertTrue(adopts())
    assertTrue(adopts(ownQueueEmpty = true, ownServerId = null))
  }

  @Test
  fun theTvsOwnSavedQueueIsLeftAlone() {
    assertFalse(adopts(savedHere = true))
  }

  @Test
  fun aFinishedQueueIsNotTakenBack() {
    assertFalse(adopts(finished = true))
    assertTrue(TvRules.queueFinished(index = 9, size = 10, positionSecs = 239.0, durationSecs = 240.0))
    assertFalse(TvRules.queueFinished(index = 8, size = 10, positionSecs = 239.0, durationSecs = 240.0))
    assertFalse(TvRules.queueFinished(index = 9, size = 10, positionSecs = 100.0, durationSecs = 240.0))
  }

  @Test
  fun aPausedQueueOfAnotherServerStays() {
    assertFalse(adopts(ownServerId = "b"))
  }

  @Test
  fun nothingIsTakenWhilePlaying() {
    assertFalse(adopts(playing = true))
  }

  // ── The playing song's server.

  @Test
  fun theSongBelongsToTheQueuesServerNotTheActiveOne() {
    assertEquals("queue", TvRules.songServerId(songServerId = null, queueServerId = "queue", activeServerId = "active"))
  }

  @Test
  fun aSongOfAMixedQueueKeepsItsOwnServer() {
    assertEquals("other", TvRules.songServerId(songServerId = "other", queueServerId = "queue", activeServerId = "active"))
  }

  @Test
  fun withoutAQueueTheActiveServerAnswers() {
    assertEquals("active", TvRules.songServerId(songServerId = null, queueServerId = null, activeServerId = "active"))
  }

  // ── Hot cache.

  @Test
  fun audioIsKept() {
    assertTrue(TvRules.cacheable(200, "audio/flac", expectedBytes = 1000, writtenBytes = 1000))
    assertTrue(TvRules.cacheable(200, "application/octet-stream", expectedBytes = -1, writtenBytes = 5000))
  }

  @Test
  fun aSubsonicErrorWithStatus200IsNotKept() {
    assertFalse(TvRules.cacheable(200, "text/xml; charset=utf-8", expectedBytes = 180, writtenBytes = 180))
    assertFalse(TvRules.cacheable(200, "application/json", expectedBytes = -1, writtenBytes = 90))
  }

  @Test
  fun aBrokenOffDownloadIsNotKept() {
    assertFalse(TvRules.cacheable(200, "audio/mpeg", expectedBytes = 9000, writtenBytes = 4000))
    assertFalse(TvRules.cacheable(404, "audio/mpeg", expectedBytes = -1, writtenBytes = 10))
  }

  // ── The tilted cover.

  @Test
  fun aNewAlbumSwings() {
    assertEquals(TvRules.CoverStep.Swing, TvRules.coverStep(artChanged = true, atRest = false))
  }

  @Test
  fun aSwingCutShortComesBackToRest() {
    assertEquals(TvRules.CoverStep.Settle, TvRules.coverStep(artChanged = false, atRest = false))
  }

  @Test
  fun theSameAlbumAtRestNods() {
    assertEquals(TvRules.CoverStep.Nod, TvRules.coverStep(artChanged = false, atRest = true))
  }

  // ── Pause while a song loads.

  @Test
  fun aPauseWhileASongLoadsHoldsIt() {
    assertEquals(Toggle.Hold, TvRules.toggle(playing = false, needsStart = false, starting = true))
    assertEquals(Toggle.Hold, TvRules.toggle(playing = true, needsStart = false, starting = true))
  }

  @Test
  fun playAfterAHoldLetsItGo() {
    assertEquals(Toggle.Release, TvRules.toggle(playing = false, needsStart = false, starting = true, held = true))
    assertEquals(Toggle.Release, TvRules.play(playing = false, needsStart = false, starting = true, held = true))
  }

  // ── Play (a remote, the session, a handover), never a pause.

  @Test
  fun playWhileASongLoadsLetsItStart() {
    // A fresh hub handover starts the first song and then says Play: it held the song
    // (desktop card Play on the TV left the album paused, 06.12.2026).
    assertEquals(null, TvRules.play(playing = false, needsStart = false, starting = true))
  }

  @Test
  fun playOnAPlayingSongChangesNothing() {
    assertEquals(null, TvRules.play(playing = true, needsStart = false))
    assertEquals(null, TvRules.play(playing = true, needsStart = true))
  }

  @Test
  fun playStartsAPausedSong() {
    assertEquals(Toggle.Resume, TvRules.play(playing = false, needsStart = false))
    assertEquals(Toggle.Restart, TvRules.play(playing = false, needsStart = true))
  }

  // ── "Play next" in gapless.

  @Test
  fun playNextFollowsTheSongTheEngineAlreadyHolds() {
    assertEquals(3, TvRules.insertNextAt(index = 1, chained = 2, size = 5))
  }

  @Test
  fun playNextWithoutAChainGoesRightAfter() {
    assertEquals(2, TvRules.insertNextAt(index = 1, chained = -1, size = 5))
    assertEquals(2, TvRules.insertNextAt(index = 1, chained = 2, size = 2))
  }

  // ── Lucky Mix note.

  @Test
  fun aFailedLuckyMixNeverHidesWhatPlays() {
    assertTrue(TvRules.showLuckyNote(building = true, failed = false, hasSong = true))
    assertTrue(TvRules.showLuckyNote(building = false, failed = true, hasSong = false))
    assertFalse(TvRules.showLuckyNote(building = false, failed = true, hasSong = true))
  }

  // ── Backdrop cache by bytes.

  @Test
  fun aPictureCountsByItsPixels() {
    assertEquals(960 * 540 * 4, TvRules.bitmapBytes(960, 540))
    assertEquals(1, TvRules.bitmapBytes(0, 0))
  }

  @Test
  fun twelveScreenPicturesFillTheBudgetAndLargerOnesFewerSlots() {
    assertEquals(12, TvRules.BACKDROP_CACHE_BYTES / TvRules.bitmapBytes(960, 540))
    assertEquals(3, TvRules.BACKDROP_CACHE_BYTES / TvRules.bitmapBytes(1920, 1080))
  }

  // ── Radio stream addresses from the server.

  @Test
  fun aStationPlaysOnlyFromTheWeb() {
    assertTrue(TvRules.webStream("https://radio.example/live"))
    assertTrue(TvRules.webStream("HTTP://radio.example:8000/stream"))
    assertFalse(TvRules.webStream("file:///data/data/dev.psysonic.player/shared_prefs/x.xml"))
    assertFalse(TvRules.webStream("content://evil/stream"))
    assertFalse(TvRules.webStream("javascript:alert(1)"))
    assertFalse(TvRules.webStream("radio.example/live"))
    assertFalse(TvRules.webStream("https://"))
  }

  // ── Where a handed-over song goes on.

  private fun handover(
    fresh: Boolean = false,
    hubTrackId: String? = "t1",
    hubSec: Double? = 100.0,
    hubPlaying: Boolean = true,
    ageMs: Long = 2_000,
    trackId: String? = "t1",
    duration: Double = 240.0,
  ) = TvRules.handoverPosition(fresh, hubTrackId, hubSec, hubPlaying, ageMs, trackId, duration)

  @Test
  fun aPlayingSongGoesOnWhereTheHubSawItPlusTheTimeSince() {
    assertEquals(102.0, handover()!!, 0.001)
  }

  @Test
  fun aPausedSongGoesOnExactlyWhereItStopped() {
    assertEquals(100.0, handover(hubPlaying = false)!!, 0.001)
  }

  @Test
  fun theServersPositionStaysForAnotherSongOrAFreshStart() {
    assertEquals(null, handover(trackId = "t2"))
    assertEquals(null, handover(fresh = true))
    assertEquals(null, handover(hubSec = null))
  }

  @Test
  fun theHandoverPositionStaysInsideTheSong() {
    assertEquals(239.5, handover(hubSec = 239.0, ageMs = 5_000)!!, 0.001)
    assertEquals(100.0, handover(ageMs = -3_000)!!, 0.001)
  }

  // ── The hub code page.

  @Test
  fun anApprovedCodeIsDone() {
    assertEquals(TvRules.HubPoll.Done, TvRules.hubPoll("approved", now = 1_000, expiresAt = 300_000))
  }

  @Test
  fun aCodeThatRanOutIsReplacedEvenWithoutAnAnswer() {
    // Offline the poll only ever says "pending": the time decides.
    assertEquals(TvRules.HubPoll.NewCode, TvRules.hubPoll("pending", now = 300_001, expiresAt = 300_000))
    assertEquals(TvRules.HubPoll.NewCode, TvRules.hubPoll(null, now = 300_001, expiresAt = 300_000))
    assertEquals(TvRules.HubPoll.NewCode, TvRules.hubPoll("expired", now = 1_000, expiresAt = 300_000))
  }

  @Test
  fun aWaitingCodeWaits() {
    assertEquals(TvRules.HubPoll.Wait, TvRules.hubPoll("pending", now = 1_000, expiresAt = 300_000))
    assertEquals(TvRules.HubPoll.Wait, TvRules.hubPoll(null, now = 1_000, expiresAt = 300_000))
  }

  // ── How long ago a sync was.

  @Test
  fun syncAgoPicksTheUnit() {
    assertEquals(TvRules.AgoUnit.JustNow to 0, TvRules.syncAgo(30_000))
    assertEquals(TvRules.AgoUnit.Minutes to 5, TvRules.syncAgo(5 * 60_000L))
    assertEquals(TvRules.AgoUnit.Hours to 3, TvRules.syncAgo(3 * 3_600_000L + 120_000))
    assertEquals(TvRules.AgoUnit.Days to 2, TvRules.syncAgo(2 * 86_400_000L))
    assertEquals(TvRules.AgoUnit.JustNow to 0, TvRules.syncAgo(-5_000))
  }

  @Test
  fun settingNotesGetMoreLinesAsTheFontGrows() {
    assertEquals(2, TvRules.noteLines(1f))
    assertEquals(2, TvRules.noteLines(0.85f))
    assertEquals(3, TvRules.noteLines(1.15f))
    assertEquals(3, TvRules.noteLines(1.3f))
    assertEquals(4, TvRules.noteLines(2f))
    assertEquals(4, TvRules.noteLines(3f))
  }
}
