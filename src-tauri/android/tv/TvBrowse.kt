package dev.psysonic.player

import android.view.KeyEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import dev.psysonic.player.TvFieldSpeech.fieldLabel
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

// ── Stage 4 (Frank's picks, 03.12.2026): search A, favorites B (tabs), playlists B (list and
// songs side by side). Search and favorites come from the local index through the web side,
// the server answers when the index has nothing; playlists come from the server.

/** Artists, albums and songs, as search and favorites answer them. */
class TvLists(val artists: List<TvArtist>, val albums: List<TvAlbum>, val songs: List<TvSong>) {
  val isEmpty get() = artists.isEmpty() && albums.isEmpty() && songs.isEmpty()
}

private fun tvListsOf(o: JSONObject?): TvLists {
  fun <T> JSONArray?.each(f: (JSONObject) -> T): List<T> = if (this == null) emptyList() else List(length()) { f(getJSONObject(it)) }
  return TvLists(
    artists = o?.optJSONArray("artists").each {
      TvArtist(
        it.getString("id"), it.optString("name"), it.optString("coverArt").ifEmpty { null }.takeIf { _ -> !it.isNull("coverArt") }, it.optInt("albumCount"),
        serverId = it.optString("serverId").ifEmpty { null }.takeIf { _ -> !it.isNull("serverId") },
      )
    },
    albums = o?.optJSONArray("albums").each(::tvAlbumOf),
    songs = o?.optJSONArray("songs").each(::tvSongOf),
  )
}

fun songDetail(song: TvSong) = listOf(song.artist, song.album).filter { it.isNotEmpty() }.joinToString(" · ")

// ── Search (draft A): the field on top, results as rows below, while typing.
class TvSearchMemory {
  var query by mutableStateOf("")
  var lists by mutableStateOf<TvLists?>(null)
}

@Composable
fun TvSearchPage(
  web: TvWeb,
  server: TvServer,
  player: TvPlayer.State,
  memory: TvSearchMemory,
  onOpenAlbum: (TvAlbum) -> Unit,
  onOpenArtist: (TvArtist) -> Unit,
) {
  val fieldFocus = remember { FocusRequester() }
  var searching by remember { mutableStateOf(false) }
  val entry = LocalTvPageEntry.current
  LaunchedEffect(Unit) { entry.focus(fieldFocus) }
  // Asks a short moment after the last letter, so typing stays smooth.
  LaunchedEffect(memory.query) {
    val q = memory.query.trim()
    if (q.isEmpty()) {
      memory.lists = null
      return@LaunchedEffect
    }
    delay(350)
    searching = true
    val asked = System.currentTimeMillis()
    val o = tvAttempt { web.call("search", JSONObject().put("serverId", server.id).put("q", q)) as? JSONObject }.getOrNull()
    android.util.Log.i("PsysonicTv", "search answered after ${System.currentTimeMillis() - asked} ms")
    memory.lists = tvListsOf(o)
    searching = false
  }

  val lists = memory.lists
  LazyColumn(
    Modifier.fillMaxSize(),
    contentPadding = PaddingValues(top = 14.dp, bottom = 27.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        TvSearchField(memory.query, { memory.query = it }, fieldFocus, Modifier.width(480.dp))
      }
    }
    when {
      lists == null && !searching -> {}
      lists == null || (searching && lists.isEmpty) -> item { TvHint(TvText.loading) }
      lists.isEmpty -> item { TvHint(TvText.searchNothing) }
      else -> {
        if (lists.artists.isNotEmpty()) {
          item { TvSectionTitle(TvText.artists) }
          item {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              itemsIndexed(lists.artists, key = { _, a -> "ar-${a.key}" }) { _, artist ->
                TvArtistCard(server, artist, Modifier) { onOpenArtist(artist) }
              }
            }
          }
        }
        if (lists.albums.isNotEmpty()) {
          item { TvSectionTitle(TvText.albums) }
          item {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              itemsIndexed(lists.albums, key = { _, a -> "al-${a.key}" }) { _, album ->
                TvAlbumCard(server, album, Modifier) { onOpenAlbum(album) }
              }
            }
          }
        }
        if (lists.songs.isNotEmpty()) {
          item { TvSectionTitle(TvText.songs) }
          itemsIndexed(lists.songs, key = { i, s -> "so-${s.id}-$i" }) { index, song ->
            Box(Modifier.padding(horizontal = 24.dp)) {
              TvTrackRow(
                number = (index + 1).toString(),
                title = song.title,
                duration = song.duration,
                playing = player.current?.id == song.id,
                detail = songDetail(song),
              ) { TvPlayer.playQueue(server, lists.songs, index) }
            }
          }
        }
      }
    }
  }
}

/** The search field. OK on the remote opens the TV's keyboard, with voice input where it has one. */
@Composable
private fun TvSearchField(value: String, onChange: (String) -> Unit, focus: FocusRequester, modifier: Modifier) {
  val keyboard = LocalSoftwareKeyboardController.current
  val focusManager = LocalFocusManager.current
  var focused by remember { mutableStateOf(false) }
  val shape = RoundedCornerShape(22.dp)
  BasicTextField(
    value = value,
    onValueChange = onChange,
    singleLine = true,
    textStyle = TextStyle(fontSize = 16.sp, color = if (focused) TvColors.Base else TvColors.Text),
    cursorBrush = SolidColor(TvColors.MauveDeep),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search, autoCorrectEnabled = false),
    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
    modifier = modifier
      .height(44.dp)
      .focusRequester(focus)
      .onFocusChanged { focused = it.isFocused }
      .onPreviewKeyEvent { event ->
        val code = event.nativeKeyEvent.keyCode
        val down = event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN
        when {
          event.nativeKeyEvent.action == KeyEvent.ACTION_UP && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) -> {
            keyboard?.show()
            true
          }
          // The text field would keep the arrows for its cursor; on the TV they leave it
          // (down to the results, left to the menu). The keyboard has its own cursor keys.
          down && code == KeyEvent.KEYCODE_DPAD_DOWN -> focusManager.moveFocus(FocusDirection.Down)
          down && code == KeyEvent.KEYCODE_DPAD_LEFT -> focusManager.moveFocus(FocusDirection.Left)
          else -> false
        }
      }
      .fieldLabel(TvText.searchField),
    decorationBox = { inner ->
      Row(
        Modifier
          .fillMaxSize()
          .background(if (focused) TvColors.Text else TvColors.Surface0, shape)
          .then(if (focused) Modifier.border(BorderStroke(TvFocus.edge, TvColors.Mauve), shape) else Modifier)
          .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        TvIcon(TvIconPaths.Search, tint = if (focused) TvColors.Base else TvColors.Subtext, size = 18.dp)
        Box(Modifier.weight(1f)) {
          if (value.isEmpty()) TvLabel(TvText.searchPlaceholder, fontSize = 16.sp, color = if (focused) TvColors.Surface1 else TvColors.Subtext)
          inner()
        }
      }
    },
  )
}

@Composable
fun TvHint(text: String) {
  TvLabel(text, fontSize = 13.sp, color = TvColors.Subtext, modifier = Modifier.padding(start = 24.dp, top = 4.dp))
}

// ── Favorites (draft B): tabs for albums, artists and songs, the grid or the list below.
enum class TvFavoritesTab(private val text: () -> String) {
  Albums({ TvText.albums }), Artists({ TvText.artists }), Songs({ TvText.songs });

  /** Read when drawn: a changed language shows at once. */
  val label: String get() = text()
}

class TvFavoritesMemory {
  var tab by mutableStateOf(TvFavoritesTab.Albums)
  var lists by mutableStateOf<TvLists?>(null)
}

@Composable
fun TvFavoritesPage(
  web: TvWeb,
  server: TvServer,
  player: TvPlayer.State,
  memory: TvFavoritesMemory,
  onOpenAlbum: (TvAlbum) -> Unit,
  onOpenArtist: (TvArtist) -> Unit,
) {
  val tabFocus = remember { FocusRequester() }
  // Fresh each visit: a heart set elsewhere shows up here.
  LaunchedEffect(Unit) {
    val o = tvAttempt { web.call("starred", JSONObject().put("serverId", server.id)) as? JSONObject }.getOrNull()
    memory.lists = tvListsOf(o)
  }
  val entry = LocalTvPageEntry.current
  LaunchedEffect(Unit) { entry.focus(tabFocus) }

  val lists = memory.lists
  Column(Modifier.fillMaxSize()) {
    // Fixed height: the play buttons of the songs tab must not push the tabs down.
    Row(
      Modifier.fillMaxWidth().height(54.dp).padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 4.dp).focusGroup(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      TvLabel(TvText.favorites, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = TvFonts.Display, color = TvColors.Text, modifier = Modifier.semantics { heading() })
      Spacer(Modifier.width(16.dp))
      // Coming up from the list lands on the open tab, not on whichever is nearest (the tab
      // follows the focus, so the nearest one would switch it).
      Row(Modifier.focusRestorer(tabFocus).focusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (tab in TvFavoritesTab.entries) {
          val count = when (tab) {
            TvFavoritesTab.Albums -> lists?.albums?.size
            TvFavoritesTab.Artists -> lists?.artists?.size
            TvFavoritesTab.Songs -> lists?.songs?.size
          }
          Box(if (tab == memory.tab) Modifier.focusRequester(tabFocus) else Modifier) {
            TvChip(if (count != null) "${tab.label} $count" else tab.label, selected = tab == memory.tab, selectOnFocus = true) { memory.tab = tab }
          }
        }
      }
      Spacer(Modifier.weight(1f))
      if (memory.tab == TvFavoritesTab.Songs && !lists?.songs.isNullOrEmpty()) {
        val songs = lists!!.songs
        TvPill(TvText.playAll, TvIconPaths.Play, Modifier, filledIcon = true) { TvPlayer.playQueue(server, songs) }
        TvPill(TvText.shuffle, TvIconPaths.Shuffle, Modifier) { TvPlayer.playQueue(server, songs.shuffled()) }
      }
    }
    when {
      lists == null -> TvHint(TvText.loading)
      lists.isEmpty -> TvHint(TvText.noFavorites)
      memory.tab == TvFavoritesTab.Albums -> TvCardGrid(lists.albums, { it.key }) { album, m -> TvAlbumCard(server, album, m) { onOpenAlbum(album) } }
      memory.tab == TvFavoritesTab.Artists -> TvCardGrid(lists.artists, { it.key }) { artist, m -> TvArtistCard(server, artist, m) { onOpenArtist(artist) } }
      else -> LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        itemsIndexed(lists.songs, key = { i, s -> "fav-${s.id}-$i" }) { index, song ->
          TvTrackRow(
            number = (index + 1).toString(),
            title = song.title,
            duration = song.duration,
            playing = player.current?.id == song.id,
            detail = songDetail(song),
          ) { TvPlayer.playQueue(server, lists.songs, index) }
        }
      }
    }
  }
}

@Composable
private fun <T> TvCardGrid(items: List<T>, keyOf: (T) -> String, card: @Composable (T, Modifier) -> Unit) {
  if (items.isEmpty()) {
    TvHint(TvText.nothingYet)
    return
  }
  LazyVerticalGrid(
    columns = GridCells.Fixed(6),
    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 27.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    gridItemsIndexed(items, key = { _, item -> keyOf(item) }) { _, item ->
      Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) { card(item, Modifier) }
    }
  }
}

// ── Playlists (draft B): the list on the left, the chosen one's songs on the right at once.
data class TvPlaylist(val id: String, val name: String, val songCount: Int, val duration: Double, val serverId: String? = null)

class TvPlaylistsMemory {
  val playlists = mutableStateListOf<TvPlaylist>()
  var loaded by mutableStateOf(false)
  var chosen by mutableStateOf<String?>(null)
}

@Composable
fun TvPlaylistsPage(web: TvWeb, server: TvServer, player: TvPlayer.State, memory: TvPlaylistsMemory, onOpenPlayer: () -> Unit) {
  val listFocus = remember { FocusRequester() }
  val playFocus = remember { FocusRequester() }
  val entryFocus = remember { FocusRequester() }
  val songsFocus = remember { FocusRequester() }
  val songs = remember { mutableStateListOf<TvSong>() }
  var songsFor by remember { mutableStateOf<String?>(null) }
  val scope = rememberCoroutineScope()

  LaunchedEffect(Unit) {
    val list = tvAttempt { web.call("playlists", JSONObject().put("serverId", server.id)) as? JSONArray }.getOrNull()
    memory.playlists.clear()
    if (list != null) {
      for (i in 0 until list.length()) {
        val o = list.getJSONObject(i)
        memory.playlists += TvPlaylist(
          o.getString("id"), o.optString("name"), o.optInt("songCount"), o.optDouble("duration", 0.0),
          serverId = o.optString("serverId").ifEmpty { null }.takeIf { !o.isNull("serverId") },
        )
      }
    }
    memory.loaded = true
    if (memory.chosen == null || memory.playlists.none { it.id == memory.chosen }) memory.chosen = memory.playlists.firstOrNull()?.id
  }
  val entry = LocalTvPageEntry.current
  LaunchedEffect(memory.loaded) { if (memory.loaded && memory.playlists.isNotEmpty()) entry.focus(entryFocus) }
  // The songs follow the focus in the list, a short moment after it settles.
  LaunchedEffect(memory.chosen) {
    val id = memory.chosen ?: return@LaunchedEffect
    delay(250)
    val from = memory.playlists.firstOrNull { it.id == id }?.serverId ?: server.id
    val list = tvAttempt { web.call("playlist", JSONObject().put("serverId", from).put("playlistId", id)) as? JSONArray }.getOrNull()
    songs.clear()
    if (list != null) for (i in 0 until list.length()) songs += tvSongOf(list.getJSONObject(i))
    songsFor = id
  }

  if (!memory.loaded) {
    TvHint(TvText.loading)
    return
  }
  if (memory.playlists.isEmpty()) {
    Column(Modifier.padding(top = 14.dp)) {
      TvLabel(TvText.playlists, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = TvFonts.Display, color = TvColors.Text, modifier = Modifier.padding(start = 24.dp).semantics { heading() })
      TvHint(TvText.noPlaylists)
    }
    return
  }
  val chosen = memory.playlists.firstOrNull { it.id == memory.chosen }
  Row(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
    Column(Modifier.width(260.dp).fillMaxHeight()) {
      TvLabel(TvText.playlists, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = TvFonts.Display, color = TvColors.Text, modifier = Modifier.semantics { heading() })
      Spacer(Modifier.height(10.dp))
      LazyColumn(
        Modifier.weight(1f).focusRequester(listFocus).focusRestorer(entryFocus),
        contentPadding = PaddingValues(bottom = 27.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        itemsIndexed(memory.playlists, key = { _, p -> p.id }) { _, p ->
          TvPlaylistRow(
            p,
            chosen = p.id == memory.chosen,
            modifier = Modifier
              .then(if (p.id == memory.chosen) Modifier.focusRequester(entryFocus) else Modifier)
              .onFocusChanged { if (it.isFocused) memory.chosen = p.id }
              .focusProperties { right = songsFocus },
          ) { scope.launch { focusWhenReady(playFocus) } }
        }
      }
    }
    Column(
      Modifier
        .weight(1f)
        .fillMaxHeight()
        .background(TvColors.Mantle, RoundedCornerShape(12.dp))
        .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (chosen != null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Column(Modifier.weight(1f)) {
            TvLabel(chosen.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = TvFonts.Display, color = TvColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TvLabel("${TvText.tracks(chosen.songCount)} · ${TvText.minutes(chosen.duration)}", fontSize = 12.sp, color = TvColors.Subtext)
          }
          val ready = songsFor == chosen.id && songs.isNotEmpty()
          // Playing the whole list opens the player (Frank, 04.12.2026).
          TvPill(TvText.play, TvIconPaths.Play, Modifier.focusRequester(playFocus).focusProperties { left = entryFocus }, filledIcon = true) {
            if (ready) {
              TvPlayer.playQueue(server, songs.toList(), source = TvPlayer.Source("playlist", chosen.id, chosen.name))
              onOpenPlayer()
            }
          }
          TvRoundButton(TvText.shuffle, TvIconPaths.Shuffle) {
            if (ready) {
              TvPlayer.playQueue(server, songs.shuffled())
              onOpenPlayer()
            }
          }
        }
      }
      if (songsFor != memory.chosen) {
        TvLabel(TvText.loading, fontSize = 13.sp, color = TvColors.Subtext)
      } else {
        LazyColumn(
          Modifier.weight(1f).focusRestorer(songsFocus),
          contentPadding = PaddingValues(bottom = 13.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          itemsIndexed(songs, key = { i, s -> "pl-${s.id}-$i" }) { index, song ->
            TvTrackRow(
              number = (index + 1).toString(),
              title = song.title,
              duration = song.duration,
              playing = player.current?.id == song.id,
              modifier = Modifier
                .then(if (index == 0) Modifier.focusRequester(songsFocus) else Modifier)
                .focusProperties { left = entryFocus },
              detail = songDetail(song),
            ) { TvPlayer.playQueue(server, songs.toList(), index, source = chosen?.let { TvPlayer.Source("playlist", it.id, it.name) }) }
          }
        }
      }
    }
  }
}

@Composable
private fun TvPlaylistRow(p: TvPlaylist, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
  val shape = RoundedCornerShape(10.dp)
  Surface(
    onClick = onClick,
    modifier = modifier.fillMaxWidth().height(40.dp).speaks(p.name, TvText.tracks(p.songCount)),
    shape = ClickableShape(10),
    colors = TvFocus.colors(container = if (chosen) TvColors.Surface0 else TvColors.Base),
    border = TvFocus.border(shape),
    scale = TvFocus.scale(),
  ) {
    val focusedLook = LocalContentColor.current == TvColors.Base
    Row(Modifier.fillMaxSize().silent().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      TvLabel(p.name, fontSize = 14.sp, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
      TvLabel(p.songCount.toString(), fontSize = 12.sp, color = if (focusedLook) TvColors.Surface1 else TvColors.Overlay2)
    }
  }
}
