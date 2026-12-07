package dev.psysonic.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvHubReportTest {

  private val queue = listOf("a", "b", "c")

  private fun TvHubReport.at(now: Long, position: Double = 10.0, playing: Boolean = false, queueIds: List<String> = queue) =
    decide(songId = "a", playing = playing, index = 0, queueIds = queueIds, position = position, now = now)

  @Test
  fun theFirstReportCarriesTheQueue() {
    val report = TvHubReport().at(1_000)
    assertNotNull(report)
    assertTrue(report!!.withQueue)
  }

  @Test
  fun aQueueReportThatFailedIsSentAgain() {
    val reporter = TvHubReport()
    reporter.at(1_000)!!
    // The web side did not answer: nothing delivered.
    val again = reporter.at(1_250)
    assertNotNull(again)
    assertTrue(again!!.withQueue)
  }

  @Test
  fun aDeliveredQueueIsNotSentAgain() {
    val reporter = TvHubReport()
    reporter.delivered(reporter.at(1_000)!!)
    assertNull(reporter.at(1_250))
  }

  @Test
  fun aNewWebViewGetsTheWholeStateAgain() {
    val reporter = TvHubReport()
    reporter.delivered(reporter.at(1_000)!!)
    reporter.reset()
    val report = reporter.at(1_250)
    assertNotNull(report)
    assertTrue(report!!.withQueue)
  }

  @Test
  fun aJumpInTheSongIsReportedAsSeek() {
    val reporter = TvHubReport()
    reporter.delivered(reporter.at(1_000, position = 10.0)!!)
    val report = reporter.at(1_250, position = 60.0)
    assertNotNull(report)
    assertTrue(report!!.seeked)
    assertFalse(report.withQueue)
  }

  @Test
  fun aPlayingSongIsReportedEveryFiveSeconds() {
    val reporter = TvHubReport()
    reporter.delivered(reporter.at(1_000, position = 0.0, playing = true)!!)
    assertNull(reporter.at(3_000, position = 2.0, playing = true))
    val report = reporter.at(6_500, position = 5.5, playing = true)
    assertNotNull(report)
    assertEquals(false, report!!.withQueue)
  }
}
