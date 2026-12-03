package dev.psysonic.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class TvPage(val label: String, val icon: String) {
  Start(TvText.start, TvIconPaths.Start),
  Search(TvText.search, TvIconPaths.Search),
  NowPlaying(TvText.nowPlaying, TvIconPaths.Now),
  RandomMix(TvText.randomMix, TvIconPaths.Shuffle),
  New(TvText.newReleases, TvIconPaths.Fresh),
  Favorites(TvText.favorites, TvIconPaths.Favorites),
  Albums(TvText.albums, TvIconPaths.Albums),
  Artists(TvText.artists, TvIconPaths.Artists),
  Genres(TvText.genres, TvIconPaths.Genres),
  Playlists(TvText.playlists, TvIconPaths.Playlists),
  Radio(TvText.radio, TvIconPaths.Radio),
  Settings(TvText.settings, TvIconPaths.Settings),
}

private val RailClosed = 56.dp
private val RailOpen = 210.dp

/** Signed in: the rail on the left, the chosen page beside it. */
@Composable
fun TvHome(web: TvWeb, server: TvServer) {
  var page by remember { mutableStateOf(TvPage.Start) }
  var railOpen by remember { mutableStateOf(false) }
  val player by TvPlayer.state.collectAsState()
  val scope = rememberCoroutineScope()

  // Back on a page goes to the start page; on the start page the activity's own Back
  // (TvNative) sends the app to the background, playback goes on.
  BackHandler(enabled = page != TvPage.Start) { page = TvPage.Start }

  fun playAlbum(albumId: String) {
    scope.launch {
      runCatching {
        val list = web.call("albumTracks", JSONObject().put("serverId", server.id).put("albumId", albumId)) as? JSONArray
          ?: return@runCatching
        val songs = List(list.length()) { i ->
          val s = list.getJSONObject(i)
          TvSong(
            id = s.getString("id"),
            title = s.optString("title"),
            artist = s.optString("artist"),
            album = s.optString("album"),
            albumId = s.optString("albumId").ifEmpty { null },
            coverArt = s.optString("coverArt").ifEmpty { null },
            duration = s.optDouble("duration", 0.0),
            suffix = s.optString("suffix").ifEmpty { null },
          )
        }
        TvPlayer.playQueue(server, songs)
      }
    }
  }

  Box(Modifier.fillMaxSize().background(TvColors.Base)) {
    Box(Modifier.fillMaxSize().padding(start = RailClosed)) {
      when (page) {
        TvPage.Start -> TvStart(server, player, onPlayAlbum = ::playAlbum, onOpenPlayer = { page = TvPage.NowPlaying })
        TvPage.NowPlaying -> TvNowPlaying(server, player)
        else -> TvNotBuilt(page)
      }
    }
    if (railOpen) Box(Modifier.fillMaxSize().background(TvColors.Crust.copy(alpha = 0.72f)))
    TvRail(
      page = page,
      open = railOpen,
      showNowPlaying = player.current != null,
      nowPlayingLine = player.current?.let { "${it.title} · ${it.artist}" },
      onOpenChange = { railOpen = it },
      onPick = { page = it },
    )
  }
}

@Composable
private fun TvRail(
  page: TvPage,
  open: Boolean,
  showNowPlaying: Boolean,
  nowPlayingLine: String?,
  onOpenChange: (Boolean) -> Unit,
  onPick: (TvPage) -> Unit,
) {
  val width by animateDpAsState(if (open) RailOpen else RailClosed, label = "rail")
  val activeFocus = remember { FocusRequester() }
  val entries = TvPage.entries.filter { it != TvPage.NowPlaying || showNowPlaying }
  Column(
    Modifier
      .width(width)
      .fillMaxHeight()
      .background(TvColors.Mantle)
      .padding(horizontal = 12.dp, vertical = 14.dp)
      .semantics { contentDescription = TvText.library }
      .onFocusChanged { onOpenChange(it.hasFocus) }
      .focusRestorer(activeFocus)
      .focusGroup(),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Box(Modifier.height(36.dp).padding(start = 4.dp), contentAlignment = Alignment.CenterStart) {
      if (open) Image(TvWordmark, contentDescription = "Psysonic", modifier = Modifier.width(125.dp))
      else Image(TvMark, contentDescription = "Psysonic", modifier = Modifier.width(22.dp))
    }
    Spacer(Modifier.height(4.dp))
    for (entry in entries) {
      val active = entry == page
      val shape = RoundedCornerShape(8.dp)
      Surface(
        onClick = { onPick(entry) },
        modifier = Modifier
          .fillMaxWidth()
          .height(if (entry == TvPage.NowPlaying && open) 40.dp else 32.dp)
          .then(if (active) Modifier.focusRequester(activeFocus) else Modifier)
          .semantics { contentDescription = entry.label },
        shape = ClickableShape(8),
        colors = TvFocus.colors(
          container = if (active) TvColors.Mauve.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent,
          content = if (active) TvColors.Mauve else TvColors.Subtext,
        ),
        border = TvFocus.border(shape),
        scale = TvFocus.scale(),
      ) {
        Row(
          Modifier.fillMaxSize().padding(horizontal = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          TvIcon(entry.icon, tint = LocalContentColor.current, size = 18.dp)
          if (open) {
            Column {
              Text(entry.label, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
              if (entry == TvPage.NowPlaying && nowPlayingLine != null) {
                Text(nowPlayingLine, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = LocalContentColor.current.copy(alpha = 0.8f))
              }
            }
          }
        }
      }
    }
  }
}

// ── Start, version B: "Continue listening" as a row of wide cards, then rows of albums.
@Composable
private fun TvStart(server: TvServer, player: TvPlayer.State, onPlayAlbum: (String) -> Unit, onOpenPlayer: () -> Unit) {
  val recent by produceState<List<TvAlbum>?>(null, server.id) {
    value = runCatching { TvSubsonic.albumList(server, "recent", 24) }.getOrDefault(emptyList())
  }
  val newest by produceState<List<TvAlbum>?>(null, server.id) {
    value = runCatching { TvSubsonic.albumList(server, "newest", 24) }.getOrDefault(emptyList())
  }
  val random by produceState<List<TvAlbum>?>(null, server.id) {
    value = runCatching { TvSubsonic.albumList(server, "random", 24) }.getOrDefault(emptyList())
  }
  val firstFocus = remember { FocusRequester() }
  var focusedOnce by remember { mutableStateOf(false) }
  val hasFirst = player.current != null || !recent.isNullOrEmpty()
  LaunchedEffect(hasFirst) {
    if (hasFirst && !focusedOnce) {
      focusedOnce = true
      focusWhenReady(firstFocus)
    }
  }

  LazyColumn(
    Modifier.fillMaxSize(),
    contentPadding = PaddingValues(top = 14.dp, bottom = 27.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    item {
      TvRowTitle(TvText.continueListening)
      val playingAlbum = player.current?.albumId
      val continueAlbums = recent.orEmpty().filter { it.id != playingAlbum }.take(6)
      // The "now playing" card joins at the front: show it instead of leaving it cut off
      // at the left edge, where Left would land on it instead of reaching the rail.
      val rowState = rememberLazyListState()
      val playingNow = player.current != null
      LaunchedEffect(playingNow) { if (playingNow) rowState.scrollToItem(0) }
      LazyRow(
        Modifier.focusRestorer(firstFocus),
        state = rowState,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        val current = player.current
        if (current != null) {
          item(key = "now") {
            TvContinueCard(
              server = server,
              coverArt = current.coverArt,
              title = current.album.ifEmpty { current.title },
              subtitle = current.artist,
              share = if (player.duration > 0) (player.position / player.duration).toFloat() else 0f,
              line = "${current.title} · ${if (player.playing) TvText.playing else TvText.paused}",
              modifier = Modifier.focusRequester(firstFocus),
              onClick = onOpenPlayer,
            )
          }
        }
        itemsIndexed(continueAlbums, key = { _, a -> "c-${a.id}" }) { index, album ->
          TvContinueCard(
            server = server,
            coverArt = album.coverArt,
            title = album.name,
            subtitle = album.artist,
            share = null,
            line = TvText.tracks(album.songCount),
            modifier = if (current == null && index == 0) Modifier.focusRequester(firstFocus) else Modifier,
            onClick = { onPlayAlbum(album.id) },
          )
        }
      }
      if (recent?.isEmpty() == true && player.current == null) TvEmpty(TvText.nothingYet)
    }
    item { TvAlbumRow(TvText.newReleases, server, newest, onPlayAlbum) }
    item { TvAlbumRow(TvText.recentlyPlayed, server, recent?.drop(6), onPlayAlbum) }
    item { TvAlbumRow(TvText.random, server, random, onPlayAlbum) }
  }
}

@Composable
private fun TvRowTitle(text: String) {
  Text(
    text,
    fontSize = 17.sp,
    fontWeight = FontWeight.SemiBold,
    color = TvColors.Text,
    modifier = Modifier.padding(start = 24.dp, bottom = 6.dp).semantics { heading() },
  )
}

@Composable
private fun TvEmpty(text: String) {
  Text(text, fontSize = 13.sp, color = TvColors.Subtext, modifier = Modifier.padding(start = 24.dp))
}

@Composable
private fun TvContinueCard(
  server: TvServer,
  coverArt: String?,
  title: String,
  subtitle: String,
  share: Float?,
  line: String,
  modifier: Modifier,
  onClick: () -> Unit,
) {
  val shape = RoundedCornerShape(12.dp)
  Surface(
    onClick = onClick,
    modifier = modifier.width(270.dp).height(100.dp),
    shape = ClickableShape(12),
    colors = TvFocus.colors(container = TvColors.Surface0),
    border = TvFocus.border(shape),
    scale = TvFocus.scale(),
  ) {
    val content = LocalContentColor.current
    val focusedLook = content == TvColors.Base
    Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
      TvCover(server, coverArt, 200, RoundedCornerShape(8.dp), title, Modifier.size(84.dp))
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (focusedLook) TvColors.Surface1 else TvColors.Subtext)
        if (share != null) {
          Box(Modifier.padding(vertical = 3.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (focusedLook) TvColors.Overlay2 else TvColors.Surface1)) {
            Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).height(4.dp).background(if (focusedLook) TvColors.MauveDeep else TvColors.Mauve))
          }
        }
        Text(line, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (focusedLook) TvColors.Surface1 else TvColors.Subtext)
      }
    }
  }
}

@Composable
private fun TvAlbumRow(title: String, server: TvServer, albums: List<TvAlbum>?, onPlayAlbum: (String) -> Unit) {
  Column {
    TvRowTitle(title)
    when {
      albums == null -> TvEmpty(TvText.loading)
      albums.isEmpty() -> TvEmpty(TvText.nothingYet)
      else -> {
        val first = remember { FocusRequester() }
        LazyRow(
          Modifier.focusRestorer(first),
          contentPadding = PaddingValues(horizontal = 24.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          itemsIndexed(albums, key = { _, a -> a.id }) { index, album ->
            TvAlbumCard(server, album, if (index == 0) Modifier.focusRequester(first) else Modifier) { onPlayAlbum(album.id) }
          }
        }
      }
    }
  }
}

@Composable
private fun TvAlbumCard(server: TvServer, album: TvAlbum, modifier: Modifier, onClick: () -> Unit) {
  val shape = RoundedCornerShape(10.dp)
  Surface(
    onClick = onClick,
    modifier = modifier.width(124.dp),
    shape = ClickableShape(10),
    colors = TvFocus.colors(),
    border = TvFocus.border(shape),
    scale = TvFocus.scale(),
  ) {
    val focusedLook = LocalContentColor.current == TvColors.Base
    Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      TvCover(server, album.coverArt, 300, RoundedCornerShape(8.dp), album.name, Modifier.size(116.dp))
      Text(album.name, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
      Text(album.artist, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (focusedLook) TvColors.Surface1 else TvColors.Subtext, modifier = Modifier.padding(horizontal = 2.dp, vertical = 0.dp))
    }
  }
}

// ── Placeholders until their stage: the player (stage "Player") and the other pages.
@Composable
private fun TvNowPlaying(server: TvServer, player: TvPlayer.State) {
  val current = player.current
  val toggleFocus = remember { FocusRequester() }
  LaunchedEffect(Unit) { focusWhenReady(toggleFocus) }
  Row(
    Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp),
    horizontalArrangement = Arrangement.spacedBy(32.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    TvCover(server, current?.coverArt, 600, RoundedCornerShape(14.dp), current?.album ?: "", Modifier.size(260.dp))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(current?.title ?: TvText.nothingYet, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, color = TvColors.Text)
      Text(current?.let { "${it.artist} · ${it.album}" } ?: "", fontSize = 15.sp, color = TvColors.Subtext)
      val share = if (player.duration > 0) (player.position / player.duration).toFloat().coerceIn(0f, 1f) else 0f
      Box(Modifier.padding(top = 8.dp).width(420.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(TvColors.Surface1)) {
        Box(Modifier.fillMaxWidth(share).height(5.dp).background(TvColors.Mauve))
      }
      Text("${clock(player.position)} / ${clock(player.duration)}", fontSize = 13.sp, color = TvColors.Subtext)
      Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TvControl(TvText.previous, TvIconPaths.SkipBack, Modifier) { TvPlayer.previous() }
        TvControl(if (player.playing) TvText.pause else TvText.resume, if (player.playing) TvIconPaths.Pause else TvIconPaths.Play, Modifier.focusRequester(toggleFocus), filled = true) { TvPlayer.toggle() }
        TvControl(TvText.next, TvIconPaths.SkipForward, Modifier) { TvPlayer.next() }
      }
    }
  }
}

@Composable
private fun TvControl(label: String, icon: String, modifier: Modifier, filled: Boolean = false, onClick: () -> Unit) {
  val shape = RoundedCornerShape(22.dp)
  Surface(
    onClick = onClick,
    modifier = modifier.height(44.dp).semantics { contentDescription = label },
    shape = ClickableShape(22),
    colors = TvFocus.colors(container = TvColors.Surface0),
    border = TvFocus.border(shape),
    scale = TvFocus.scale(),
  ) {
    Row(Modifier.padding(horizontal = 18.dp).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      TvIcon(icon, tint = LocalContentColor.current, size = 18.dp, filled = filled)
      Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
  }
}

@Composable
private fun TvNotBuilt(page: TvPage) {
  Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 14.dp)) {
    Text(page.label, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = TvColors.Text, modifier = Modifier.semantics { heading() })
    Spacer(Modifier.height(8.dp))
    Text(TvText.notBuilt, fontSize = 14.sp, color = TvColors.Subtext)
  }
}

fun clock(secs: Double): String {
  val s = secs.toInt().coerceAtLeast(0)
  return "%d:%02d".format(s / 60, s % 60)
}
