package dev.psysonic.player

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The whole A–Z list, four pages at a time (measured 07.12.2026: 2.2 s instead of 7.0 s): the grid
 * still fills in the list's order.
 */
class TvAzPagesInOrderTest {

  /** A server whose pages answer only when the test says so; it counts what is asked at once. */
  private class Gates(private val lastOffset: Int) {
    val gates = HashMap<Int, CompletableDeferred<TvAzPage?>>()
    val asked = mutableListOf<Int>()
    var open = 0
    var mostOpen = 0

    suspend fun fetch(offset: Int): TvAzPage? {
      asked += offset
      open++
      mostOpen = maxOf(mostOpen, open)
      val gate = CompletableDeferred<TvAzPage?>()
      gates[offset] = gate
      return try { gate.await() } finally { open-- }
    }

    fun answer(offset: Int) {
      val album = TvAlbum(id = "a$offset", name = "Album", artist = "Band", coverArt = null, songCount = 1, duration = 1.0)
      gates.getValue(offset).complete(TvAzPage(listOf(album), fromIndex = false, done = offset >= lastOffset))
    }

    fun fail(offset: Int) {
      gates.getValue(offset).complete(null)
    }
  }

  private suspend fun settle() = repeat(20) { yield() }

  private fun page(n: Int) = n * TV_AZ_PAGE

  @Test
  fun pagesThatAnswerEarlyWaitForTheOnesBefore() = runBlocking {
    val server = Gates(lastOffset = page(3))
    val taken = mutableListOf<Int>()
    val load = launch { tvAzPagesInOrder(page(1), side = 3, fetch = server::fetch, take = { taken += it.albums.single().id.drop(1).toInt(); true }) }
    settle()
    assertEquals(listOf(page(1), page(2), page(3)), server.asked)
    // The last answers first, then the second: nothing is handed over before the first.
    server.answer(page(3))
    server.answer(page(2))
    settle()
    assertEquals(emptyList<Int>(), taken)
    server.answer(page(1))
    settle()
    assertEquals(listOf(page(1), page(2), page(3)), taken)
    load.join()
  }

  @Test
  fun neverMoreThanSideAtOnceAndNothingAfterTheLastPage() = runBlocking {
    val server = Gates(lastOffset = page(5))
    var taken = 0
    val load = launch { tvAzPagesInOrder(0, side = 2, fetch = server::fetch, take = { taken++; true }) }
    for (n in 0..5) {
      settle()
      server.answer(page(n))
    }
    load.join()
    assertEquals(6, taken)
    assertEquals(2, server.mostOpen)
    // The page asked for while the last one was still out is dropped, not taken.
    assertTrue(server.asked.size <= 7)
  }

  @Test
  fun aFailedPageStopsTheLoadAndThePagesAfterItAreDropped() = runBlocking {
    val server = Gates(lastOffset = page(9))
    val taken = mutableListOf<String>()
    val load = launch { tvAzPagesInOrder(0, side = 3, fetch = server::fetch, take = { taken += it.albums.single().id; true }) }
    settle()
    server.answer(page(2))
    server.answer(page(0))
    server.fail(page(1))
    load.join()
    // Only what came before the gap: the next visit asks again from page 1.
    assertEquals(listOf("a0"), taken)
  }

  @Test
  fun aNewSortStopsTheLoad() = runBlocking {
    val server = Gates(lastOffset = page(9))
    var taken = 0
    val load = launch { tvAzPagesInOrder(0, side = 4, fetch = server::fetch, take = { taken++; false }) }
    settle()
    server.answer(page(0))
    load.join()
    assertEquals(1, taken)
    assertEquals(4, server.asked.size)
  }

  @Test
  fun oneAtATimeAsksStrictlyOneAfterTheOther() = runBlocking {
    val server = Gates(lastOffset = page(2))
    val load = launch { tvAzPagesInOrder(0, side = 1, fetch = server::fetch, take = { true }) }
    for (n in 0..2) {
      settle()
      assertEquals(n + 1, server.asked.size)
      server.answer(page(n))
    }
    load.join()
    assertEquals(1, server.mostOpen)
    assertTrue(TV_AZ_SIDE in 2..6)
  }
}
