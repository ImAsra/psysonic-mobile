package dev.psysonic.player

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The albums page's letter bar (07.12.2026): the whole A–Z list, filtered like artists. */
class TvAlbumLettersTest {

  private fun album(id: String, name: String) =
    TvAlbum(id = id, name = name, artist = "Band", coverArt = null, songCount = 1, duration = 1.0)

  @Test
  fun anAlbumSitsUnderTheSameLetterAnArtistWould() {
    assertEquals("W", album("1", "The Wall").letter)
    assertEquals("#", album("2", "1999").letter)
    assertEquals(TV_OTHER, album("3", "...And Then").letter)
    assertEquals("A", album("4", "abbey").letter)
  }

  @Test
  fun aLetterLetsOnlyItsAlbumsThroughInTheListsOrder() {
    val all = listOf(album("1", "Abbey"), album("2", "Bad"), album("3", "The Band"), album("4", "Blue"))
    assertEquals(listOf("2", "3", "4"), tvLetterShown(all, "B") { it.letter }.map { it.id })
    assertEquals(all, tvLetterShown(all, TV_ALL) { it.letter })
  }

  @Test
  fun anEmptyLetterCanBeChosenOnlyWhileTheListStillLoads() {
    assertTrue(tvLetterUsable(count = 0, complete = false, selected = false))
    assertFalse(tvLetterUsable(count = 0, complete = true, selected = false))
    assertTrue(tvLetterUsable(count = 3, complete = true, selected = false))
    // The chosen letter keeps the focus, also when it ends up empty.
    assertTrue(tvLetterUsable(count = 0, complete = true, selected = true))
  }

  @Test
  fun theServerGivesFullPagesUntilAShortOne() = runBlocking {
    val names = (1..1200).map { album("$it", "Album $it") }
    val asked = mutableListOf<Int>()
    val server: suspend (Int, Int) -> List<TvAlbum> = { offset, size -> asked += offset; names.drop(offset).take(size) }
    val index: suspend (Int, Int) -> Pair<List<TvAlbum>, Boolean> = { _, _ -> error("the index is not asked") }
    val first = tvAzPage(0, fromIndex = false, server, index)!!
    assertEquals(TV_AZ_PAGE, first.albums.size)
    assertFalse(first.done)
    assertFalse(first.fromIndex)
    val last = tvAzPage(2 * TV_AZ_PAGE, fromIndex = false, server, index)!!
    assertEquals(1200 - 2 * TV_AZ_PAGE, last.albums.size)
    assertTrue(last.done)
    assertEquals(listOf(0, 2 * TV_AZ_PAGE), asked)
  }

  @Test
  fun theIndexStepsInOnlyWhenTheServerFailsOnTheFirstPage() = runBlocking {
    var serverAsked = 0
    val server: suspend (Int, Int) -> List<TvAlbum> = { _, _ -> serverAsked++; throw IOException("offline") }
    val index: suspend (Int, Int) -> Pair<List<TvAlbum>, Boolean> = { offset, _ -> listOf(album("i$offset", "Album")) to true }
    val first = tvAzPage(0, fromIndex = false, server, index, retryDelayMs = 0)!!
    assertTrue(first.fromIndex)
    assertFalse(first.done)
    assertEquals("i0", first.albums.single().id)
    // A later page is never taken from the index (its order differs): the load pauses instead.
    assertNull(tvAzPage(TV_AZ_PAGE, fromIndex = false, server, index, retryDelayMs = 0))
    // Once on the index, the list stays there.
    serverAsked = 0
    assertTrue(tvAzPage(1, fromIndex = true, server, index, retryDelayMs = 0)!!.fromIndex)
    assertEquals(0, serverAsked)
  }

  @Test
  fun anEmptyIndexPageEndsTheList() = runBlocking {
    val server: suspend (Int, Int) -> List<TvAlbum> = { _, _ -> throw IOException("offline") }
    val index: suspend (Int, Int) -> Pair<List<TvAlbum>, Boolean> = { _, _ -> emptyList<TvAlbum>() to true }
    assertTrue(tvAzPage(0, fromIndex = true, server, index, retryDelayMs = 0)!!.done)
  }
}
