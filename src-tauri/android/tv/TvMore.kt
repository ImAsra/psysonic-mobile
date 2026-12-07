package dev.psysonic.player

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

// The last four pages (Frank's drafts 04.12.2026: random mix B, new A, radio B, genres B).
// Random mix, genres and radio are a list on the left and its content on the right, like the
// playlists page: the content follows the focus in the list, OK on an entry goes to "Play".

/** A row in the left-hand list of a two-pane page. */
@Composable
private fun TvListRow(name: String, count: String?, chosen: Boolean, modifier: Modifier, marked: Boolean = false, onClick: () -> Unit) {
  val shape = RoundedCornerShape(10.dp)
  Surface(
    onClick = onClick,
    modifier = modifier.fillMaxWidth().height(40.dp).speaks(name, count),
    shape = ClickableShape(10),
    colors = TvFocus.colors(container = if (chosen) TvColors.Surface0 else TvColors.Base),
    border = TvFocus.border(shape),
    scale = TvFocus.scale(),
  ) {
    val focusedLook = LocalContentColor.current == TvColors.Base
    Row(Modifier.fillMaxSize().silent().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      TvLabel(name, fontSize = 14.sp, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
      if (marked) TvIcon(TvIconPaths.Favorites, if (focusedLook) TvColors.Base else TvColors.Mauve, size = 12.dp, filled = true)
      if (count != null) TvLabel(count, fontSize = 12.sp, color = if (focusedLook) TvColors.Surface1 else TvColors.Overlay2)
    }
  }
}

/** The left column: page title and the list, with the focus coming back to the chosen entry. */
@Composable
private fun <T> TvSideList(
  title: String,
  items: List<T>,
  keyOf: (T) -> String,
  chosen: String?,
  entryFocus: FocusRequester,
  rightFocus: FocusRequester,
  onChoose: (T) -> Unit,
  row: @Composable (T, Boolean, Modifier) -> Unit,
) {
  Column(Modifier.width(260.dp).fillMaxHeight()) {
    TvLabel(title, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = TvFonts.Display, color = TvColors.Text, modifier = Modifier.semantics { heading() })
    Spacer(Modifier.height(10.dp))
    LazyColumn(
      Modifier.weight(1f).focusRestorer(entryFocus),
      contentPadding = PaddingValues(bottom = 27.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      itemsIndexed(items, key = { _, it -> keyOf(it) }) { _, item ->
        val isChosen = keyOf(item) == chosen
        row(
          item,
          isChosen,
          Modifier
            .then(if (isChosen) Modifier.focusRequester(entryFocus) else Modifier)
            .onFocusChanged { if (it.isFocused) onChoose(item) }
            .focusProperties { right = rightFocus },
        )
      }
    }
  }
}

@Composable
private fun TvPaneHeader(title: String, line: String?, actions: @Composable () -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Column(Modifier.weight(1f)) {
      TvLabel(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = TvFonts.Display, color = TvColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (line != null) TvLabel(line, fontSize = 12.sp, color = TvColors.Subtext)
    }
    actions()
  }
}

private val PaneModifier = Modifier.fillMaxHeight().background(TvColors.Mantle, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 14.dp)

// ── Neu (draft A): the newest albums as the albums page shows them, without chips.
@Composable
fun TvNewPage(server: TvServer, memory: TvGridMemory<TvAlbum>, onOpen: (TvAlbum) -> Unit) {
  val scope = rememberCoroutineScope()
  fun loadMore() {
    if (memory.loading || !memory.hasMore) return
    memory.loading = true
    val offset = memory.items.size
    scope.launch {
      // Left while loading: the next visit loads again instead of finding it "busy" forever.
      try {
        val page = tvAttempt(retries = 1) { TvSubsonic.albumList(server, "newest", 60, offset) }.getOrDefault(emptyList())
        val known = memory.items.mapTo(HashSet()) { it.key }
        memory.items.addAll(page.filter { known.add(it.key) })
        memory.hasMore = page.size == 60
      } finally {
        memory.loading = false
      }
    }
  }
  LaunchedEffect(Unit) { if (memory.items.isEmpty()) loadMore() }
  LaunchedEffect(memory) {
    snapshotFlow { memory.grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
      .collect { last -> if (last >= memory.items.size - 18) loadMore() }
  }
  TvGridPage(
    title = TvText.newReleases,
    chips = {},
    letter = null,
    memory = memory,
    keyOf = { it.key },
    empty = if (memory.loading) TvText.loading else TvText.nothingYet,
  ) { album, modifier ->
    TvAlbumCard(server, album, modifier) {
      memory.lastKey = album.key
      onOpen(album)
    }
  }
}

// ── Genres (draft B): genres on the left, their albums on the right.
class TvGenresMemory {
  val genres = mutableStateListOf<TvGenre>()
  var loaded by mutableStateOf(false)
  var chosen by mutableStateOf<String?>(null)
}

/** The genre page's mix: as many songs, played like Lucky Mix (the first at once, the rest queued). */
const val TV_GENRE_MIX_SIZE = 50

@Composable
fun TvGenresPage(
  web: TvWeb,
  server: TvServer,
  memory: TvGenresMemory,
  onOpenAlbum: (TvAlbum) -> Unit,
  onOpenPlayer: () -> Unit,
) {
  val entryFocus = remember { FocusRequester() }
  val playFocus = remember { FocusRequester() }
  val albums = remember { mutableStateListOf<TvAlbum>() }
  var albumsFor by remember { mutableStateOf<String?>(null) }
  val scope = rememberCoroutineScope()

  // Opened by the focus resting on its rail entry, the page keeps its first focus for later.
  val entry = LocalTvPageEntry.current
  LaunchedEffect(Unit) {
    if (!memory.loaded) {
      val list = tvAttempt { TvSubsonic.genres(server) }.getOrDefault(emptyList())
      memory.genres.clear()
      memory.genres.addAll(list.filter { it.albumCount > 0 }.sortedByDescending { it.albumCount })
      memory.loaded = true
    }
    if (memory.chosen == null) memory.chosen = memory.genres.firstOrNull()?.name
    if (memory.genres.isNotEmpty()) entry.focus(entryFocus)
  }
  LaunchedEffect(memory.chosen) {
    val genre = memory.chosen ?: return@LaunchedEffect
    delay(250)
    val list = tvAttempt { TvSubsonic.albumList(server, "byGenre", 60, 0, genre) }.getOrDefault(emptyList())
    albums.clear()
    albums.addAll(list)
    albumsFor = genre
  }
  // "Abspielen" and "Zufällig" put every song of the genre in the queue (a genre can hold
  // thousands of albums); the mix takes 50 random ones of it instead.
  var mixing by remember { mutableStateOf(false) }
  fun mix() {
    val genre = memory.chosen ?: return
    if (mixing) return
    mixing = true
    scope.launch {
      try {
        val o = tvAttempt {
          web.call("randomMix", JSONObject().put("serverId", server.id).put("genre", genre).put("size", TV_GENRE_MIX_SIZE)) as? JSONObject
        }.getOrNull()
        val songs = (o?.optJSONArray("songs") as JSONArray?).mapObjects(::tvSongOf)
        if (songs.isEmpty()) return@launch
        TvPlayer.playQueue(server, songs)
        onOpenPlayer()
      } finally {
        mixing = false
      }
    }
  }

  if (!memory.loaded) return TvHint(TvText.loading)
  if (memory.genres.isEmpty()) return TvHint(TvText.nothingYet)
  val chosen = memory.genres.firstOrNull { it.name == memory.chosen }
  Row(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
    TvSideList(TvText.genres, memory.genres, { it.name }, memory.chosen, entryFocus, playFocus, { memory.chosen = it.name }) { g, isChosen, m ->
      TvListRow(g.name, g.albumCount.toString(), isChosen, m) { scope.launch { focusWhenReady(playFocus) } }
    }
    Column(PaneModifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      if (chosen != null) {
        TvPaneHeader(chosen.name, "${TvText.albumCount(chosen.albumCount)} · ${TvText.tracks(chosen.songCount)}") {
          TvPill(
            "${TvText.randomMix} · ${TvText.tracks(TV_GENRE_MIX_SIZE)}",
            TvIconPaths.Shuffle,
            Modifier.focusRequester(playFocus).focusProperties { left = entryFocus },
          ) { mix() }
        }
      }
      if (albumsFor != memory.chosen) {
        TvLabel(TvText.loading, fontSize = 13.sp, color = TvColors.Subtext)
      } else {
        LazyVerticalGrid(
          columns = GridCells.Fixed(5),
          contentPadding = PaddingValues(top = 6.dp, bottom = 20.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          gridItemsIndexed(albums, key = { _, a -> a.id }) { index, album ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
              TvAlbumCard(server, album, if (index % 5 == 0) Modifier.focusProperties { left = entryFocus } else Modifier) { onOpenAlbum(album) }
            }
          }
        }
      }
    }
  }
}

// ── Zufallsmix (draft B): "all genres" and the genres on the left, the mix on the right.
class TvRandomMixMemory {
  val genres = mutableStateListOf<TvGenre>()
  var loaded by mutableStateOf(false)
  /** "" = all genres. */
  var chosen by mutableStateOf("")
  val songs = mutableStateListOf<TvSong>()
  var songsFor by mutableStateOf<String?>(null)
  var size by mutableStateOf(50)
}

@Composable
fun TvRandomMixPage(web: TvWeb, server: TvServer, player: TvPlayer.State, memory: TvRandomMixMemory, onOpenPlayer: () -> Unit) {
  val entryFocus = remember { FocusRequester() }
  val playFocus = remember { FocusRequester() }
  val scope = rememberCoroutineScope()
  var round by remember { mutableStateOf(0) }

  // Opened by the focus resting on its rail entry, the page keeps its first focus for later.
  val entry = LocalTvPageEntry.current
  LaunchedEffect(Unit) {
    if (!memory.loaded) {
      val list = tvAttempt { TvSubsonic.genres(server) }.getOrDefault(emptyList())
      memory.genres.clear()
      memory.genres.addAll(list.sortedByDescending { it.songCount })
      memory.loaded = true
    }
    entry.focus(entryFocus)
  }
  // The mix follows the focus in the list; "Neu mischen" asks again for the same genre.
  LaunchedEffect(memory.chosen, round) {
    val genre = memory.chosen
    if (memory.songsFor == genre && round == 0) return@LaunchedEffect
    delay(250)
    memory.songsFor = null
    val o = tvAttempt { web.call("randomMix", JSONObject().put("serverId", server.id).put("genre", genre)) as? JSONObject }.getOrNull()
    memory.size = o?.optInt("size", memory.size) ?: memory.size
    memory.songs.clear()
    memory.songs.addAll((o?.optJSONArray("songs") as JSONArray?).mapObjects(::tvSongOf))
    memory.songsFor = genre
  }

  val all = remember(memory.genres.size) { listOf(TvGenre("", 0, 0)) + memory.genres }
  val label = { g: TvGenre -> g.name.ifEmpty { TvText.allGenres } }
  val chosenLabel = memory.chosen.ifEmpty { TvText.allGenres }
  val ready = memory.songsFor == memory.chosen && memory.songs.isNotEmpty()
  Row(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
    TvSideList(TvText.randomMix, all, { it.name }, memory.chosen, entryFocus, playFocus, { memory.chosen = it.name }) { g, isChosen, m ->
      TvListRow(label(g), if (g.name.isEmpty()) null else g.songCount.toString(), isChosen, m) { scope.launch { focusWhenReady(playFocus) } }
    }
    Column(PaneModifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      TvPaneHeader(chosenLabel, if (ready) TvText.tracks(memory.songs.size) else TvText.loading) {
        TvPill(TvText.play, TvIconPaths.Play, Modifier.focusRequester(playFocus).focusProperties { left = entryFocus }, filledIcon = true) {
          if (ready) {
            TvPlayer.playQueue(server, memory.songs.toList())
            onOpenPlayer()
          }
        }
        TvRoundButton(TvText.reshuffle, TvIconPaths.Refresh) { round += 1 }
      }
      if (ready) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 13.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          itemsIndexed(memory.songs, key = { i, s -> "mix-${s.id}-$i" }) { index, song ->
            TvTrackRow(
              number = (index + 1).toString(),
              title = song.title,
              duration = song.duration,
              playing = player.current?.id == song.id,
              modifier = Modifier.focusProperties { left = entryFocus },
              detail = songDetail(song),
            ) {
              TvPlayer.playQueue(server, memory.songs.toList(), index)
              onOpenPlayer()
            }
          }
        }
      }
    }
  }
}

// ── Radio (draft B): stations on the left, the chosen one large on the right.
/** The station playing through the web side's radio player; the queue player stops it. */
object TvRadio {
  private val _current = MutableStateFlow<TvStation?>(null)
  val current: StateFlow<TvStation?> = _current

  private val _lost = MutableStateFlow(0L)
  /** When a station last failed or went away by itself (0: never); the screens say so. */
  val lost: StateFlow<Long> = _lost

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  @Volatile private var web: TvWeb? = null

  /** Not cancelled with the page that asked (leaving it at once left a station untracked). */
  suspend fun play(web: TvWeb, station: TvStation) = withContext(NonCancellable) {
    this@TvRadio.web = web
    TvPlayer.pause()
    val args = JSONObject().put("streamUrl", station.streamUrl).put("id", station.id).put("name", station.name)
    val ok = tvAttempt { web.call("radioPlay", args) == true }.getOrDefault(false)
    android.util.Log.i("PsysonicTv", "radio ${if (ok) "playing" else "failed"}")
    _current.value = if (ok) station else null
    if (!ok) _lost.value = System.currentTimeMillis()
  }

  suspend fun stop(web: TvWeb) {
    if (_current.value == null) return
    _current.value = null
    withContext(NonCancellable) { tvAttempt { web.call("radioStop", JSONObject()) } }
  }

  /** The media session's stop (remote, assistant), from outside the screens. */
  fun stopFromSession() {
    val web = web ?: return
    scope.launch { stop(web) }
  }

  /**
   * The web side's radio player gave the station up: the stream ended, broke or stayed dead
   * after its reconnects. The page shows Play again instead of a Stop that does nothing.
   */
  fun onGone() {
    if (_current.value == null) return
    android.util.Log.i("PsysonicTv", "radio gone")
    _current.value = null
    _lost.value = System.currentTimeMillis()
  }
}

private const val RADIO_PREFS = "psysonic_tv_radio"

class TvRadioMemory {
  val stations = mutableStateListOf<TvStation>()
  var loaded by mutableStateOf(false)
  var chosen by mutableStateOf<String?>(null)
}

@Composable
fun TvRadioPage(web: TvWeb, server: TvServer, memory: TvRadioMemory) {
  val entryFocus = remember { FocusRequester() }
  val playFocus = remember { FocusRequester() }
  val scope = rememberCoroutineScope()
  val playing by TvRadio.current.collectAsState()
  // Favorites stay on the device, as on desktop (there in the browser's storage).
  val prefs = LocalContext.current.getSharedPreferences(RADIO_PREFS, Context.MODE_PRIVATE)
  var favorites by remember { mutableStateOf(prefs.getStringSet("favorites", emptySet()).orEmpty()) }
  fun keyOf(s: TvStation) = "${server.id}:${s.id}"

  // Opened by the focus resting on its rail entry, the page keeps its first focus for later.
  val entry = LocalTvPageEntry.current
  LaunchedEffect(Unit) {
    if (!memory.loaded) {
      val list = tvAttempt { TvSubsonic.radioStations(server) }.getOrDefault(emptyList())
      memory.stations.clear()
      memory.stations.addAll(list.sortedWith(compareBy({ keyOf(it) !in favorites }, { it.name.lowercase() })))
      memory.loaded = true
    }
    if (memory.chosen == null) memory.chosen = memory.stations.firstOrNull()?.id
    if (memory.stations.isNotEmpty()) entry.focus(entryFocus)
  }

  if (!memory.loaded) return TvHint(TvText.loading)
  if (memory.stations.isEmpty()) return TvHint(TvText.noStations)
  val chosen = memory.stations.firstOrNull { it.id == memory.chosen }
  Row(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
    TvSideList(TvText.radio, memory.stations, { it.id }, memory.chosen, entryFocus, playFocus, { memory.chosen = it.id }) { s, isChosen, m ->
      // OK on a station plays it at once; the focus moves to its button, now "Stop" (Frank, 05.12.2026).
      TvListRow(s.name, null, isChosen, m, marked = keyOf(s) in favorites) {
        memory.chosen = s.id
        scope.launch {
          if (playing?.id != s.id) TvRadio.play(web, s)
          focusWhenReady(playFocus)
        }
      }
    }
    Box(PaneModifier.weight(1f), contentAlignment = Alignment.Center) {
      if (chosen != null) {
        val isPlaying = playing?.id == chosen.id
        val favorite = keyOf(chosen) in favorites
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
          Box(Modifier.size(190.dp).background(TvColors.Surface0, CircleShape), contentAlignment = Alignment.Center) {
            if (chosen.coverArt != null) {
              TvCover(server, chosen.coverArt, coverPx(190.dp), CircleShape, chosen.name, Modifier.size(190.dp))
            } else {
              TvIcon(TvIconPaths.Fresh, TvColors.Mauve, size = 72.dp)
            }
          }
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TvLabel(chosen.name, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, fontFamily = TvFonts.Display, color = TvColors.Text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(420.dp))
            TvLabel(
              listOfNotNull(if (isPlaying) TvText.playing else null, chosen.homePage?.let(::hostOf)).joinToString(" · ").ifEmpty { TvText.radio },
              fontSize = 14.sp,
              color = if (isPlaying) TvColors.Mauve else TvColors.Subtext,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              TvPill(
                if (isPlaying) TvText.stop else TvText.play,
                if (isPlaying) TvIconPaths.Stop else TvIconPaths.Play,
                Modifier.focusRequester(playFocus).focusProperties { left = entryFocus },
                filledIcon = true,
              ) { scope.launch { if (isPlaying) TvRadio.stop(web) else TvRadio.play(web, chosen) } }
              TvRoundButton(if (favorite) TvText.unfavorite else TvText.favorite, TvIconPaths.Favorites, filledIcon = favorite) {
                favorites = if (favorite) favorites - keyOf(chosen) else favorites + keyOf(chosen)
                prefs.edit().putStringSet("favorites", favorites).apply()
              }
            }
          }
        }
      }
    }
  }
}

private fun hostOf(url: String): String? =
  runCatching { java.net.URI(url).host?.removePrefix("www.") }.getOrNull()
