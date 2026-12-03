package dev.psysonic.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import org.json.JSONObject

/** The groups of the TV settings (plan page, 03.12.2026); more join as their settings work on the TV. */
private enum class TvSettingsGroup(val label: String) {
  Server(TvText.groupServer),
  Playback(TvText.groupPlayback),
  General(TvText.groupGeneral),
}

/** One pick in a choice sheet. */
private data class TvChoice(val id: String, val label: String, val note: String)

/** A sheet open over the page: a choice for a row, or a question before an action. */
private sealed class TvSheet {
  class Choice(val title: String, val choices: List<TvChoice>, val current: String, val onPick: (String) -> Unit) : TvSheet()
  /** On/off switches that stay open while switching (the lyrics sources). */
  class Toggles(val title: String, val note: String) : TvSheet()
  class Confirm(val title: String, val text: String, val action: String, val onConfirm: () -> Unit) : TvSheet()
}

/** One lyrics source as the shared list holds it; the list's order is the order they are asked in. */
data class TvLyricsSource(val id: String, val enabled: Boolean)

private fun lyricsSourceName(id: String) = when (id) {
  "server" -> TvText.lyricsSourceServer
  "lrclib" -> "LRCLIB"
  "netease" -> "Netease"
  else -> id
}

private fun lyricsSourceNote(id: String) = when (id) {
  "server" -> TvText.lyricsSourceServerNote
  else -> TvText.lyricsSourceWebNote
}

private fun lyricsSourcesOf(o: JSONObject?): List<TvLyricsSource>? {
  val list = o?.optJSONArray("lyricsSources") ?: return null
  return List(list.length()) { i -> list.getJSONObject(i).let { TvLyricsSource(it.optString("id"), it.optBoolean("enabled")) } }
}

/**
 * Settings: groups on the left, the group's rows on the right with the value in the row.
 * OK on a row opens its choice as a sheet from the right; Back closes it, the focus stays on
 * the row it came from.
 */
@Composable
fun TvSettingsPage(web: TvWeb, server: TvServer) {
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  var group by remember { mutableStateOf(TvSettingsGroup.Server) }
  var sheet by remember { mutableStateOf<TvSheet?>(null) }
  var lyricsSources by remember { mutableStateOf<List<TvLyricsSource>?>(null) }
  val rowsFocus = remember { FocusRequester() }
  val groupsEntry = remember { FocusRequester() }
  var returnTo by remember { mutableStateOf<FocusRequester?>(null) }

  LaunchedEffect(Unit) {
    lyricsSources = runCatching { lyricsSourcesOf(web.call("settings") as? JSONObject) }.getOrNull() ?: emptyList()
    focusWhenReady(groupsEntry)
  }

  fun closeSheet() {
    sheet = null
    returnTo?.let { r -> scope.launch { focusWhenReady(r) } }
  }
  BackHandler(enabled = sheet != null) { closeSheet() }

  val version = remember {
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
  }

  Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(start = 40.dp, end = 48.dp, top = 27.dp, bottom = 27.dp)) {
      Text(
        TvText.settings,
        fontSize = 24.sp,
        fontWeight = FontWeight.SemiBold,
        color = TvColors.Text,
        modifier = Modifier.padding(bottom = 20.dp).semantics { heading() },
      )
      Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        // Groups: the focus picks the group, Right goes into its rows.
        Column(
          Modifier.width(220.dp).focusRestorer(groupsEntry).focusGroup(),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          for (g in TvSettingsGroup.entries) {
            TvGroupItem(
              label = g.label,
              selected = g == group,
              modifier = (if (g == group) Modifier.focusRequester(groupsEntry) else Modifier)
                .onFocusChanged { if (it.isFocused) group = g }
                .focusProperties { right = rowsFocus },
              onClick = { rowsFocus.requestFocus() },
            )
          }
        }
        Column(
          Modifier.weight(1f).focusRequester(rowsFocus).focusGroup(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          when (group) {
            TvSettingsGroup.Server -> {
              val host = server.url.removePrefix("https://").removePrefix("http://").trimEnd('/')
              // The name only when it says more than the address.
              val note = server.name.takeIf { it.isNotBlank() && it != host } ?: TvText.serverRowNote
              TvSettingRow(TvText.serverRow, note, value = host, onLeft = groupsEntry)
              TvSettingRow(TvText.userRow, TvText.userRowNote, value = server.username, onLeft = groupsEntry)
              val logoutFocus = remember { FocusRequester() }
              TvSettingRow(TvText.logoutRow, TvText.logoutRowNote, arrow = true, onLeft = groupsEntry, modifier = Modifier.focusRequester(logoutFocus)) {
                returnTo = logoutFocus
                sheet = TvSheet.Confirm(TvText.logoutRow, TvText.logoutQuestion, TvText.logoutRow) {
                  sheet = null
                  scope.launch { runCatching { web.call("logout") } }
                }
              }
            }
            TvSettingsGroup.Playback -> {
              val lyricsFocus = remember { FocusRequester() }
              val on = lyricsSources?.filter { it.enabled }?.map { lyricsSourceName(it.id) }
              val value = when {
                on == null -> TvText.loading
                on.isEmpty() -> TvText.lyricsOffValue
                else -> on.joinToString(" → ")
              }
              TvSettingRow(TvText.lyrics, TvText.lyricsRowNote, value = value, arrow = true, onLeft = groupsEntry, modifier = Modifier.focusRequester(lyricsFocus)) {
                returnTo = lyricsFocus
                sheet = TvSheet.Toggles(TvText.lyricsSourcesTitle, TvText.lyricsSourcesNote)
              }
              Text(TvText.playbackLater, fontSize = 14.sp, color = TvColors.Subtext, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
            }
            TvSettingsGroup.General -> {
              TvSettingRow(TvText.versionRow, TvText.versionRowNote, value = version, onLeft = groupsEntry)
            }
          }
        }
      }
    }

    // The sheet from the right, over a dimmed page.
    val open = sheet
    if (open != null) Box(Modifier.fillMaxSize().background(TvColors.Crust.copy(alpha = 0.6f)))
    AnimatedVisibility(
      visible = open != null,
      modifier = Modifier.align(Alignment.CenterEnd),
      enter = slideInHorizontally { it } + fadeIn(),
      exit = slideOutHorizontally { it } + fadeOut(),
    ) {
      // Keep showing the last sheet while it slides out.
      var shown by remember { mutableStateOf<TvSheet?>(null) }
      if (open != null) shown = open
      shown?.let { panel ->
        TvSheetPanel(
          panel,
          lyricsSources = lyricsSources.orEmpty(),
          onToggleLyrics = { id, enabled ->
            lyricsSources = lyricsSources?.map { if (it.id == id) it.copy(enabled = enabled) else it }
            scope.launch {
              val answer = runCatching {
                web.call("setLyricsSource", JSONObject().put("id", id).put("enabled", enabled)) as? JSONObject
              }.getOrNull()
              lyricsSourcesOf(answer)?.let { lyricsSources = it }
            }
          },
          onCancel = ::closeSheet,
        )
      }
    }
  }
}

@Composable
private fun TvGroupItem(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
  val shape = RoundedCornerShape(10.dp)
  Surface(
    onClick = onClick,
    modifier = modifier.fillMaxWidth().height(48.dp).semantics { this.selected = selected },
    shape = ClickableShape(10),
    colors = TvFocus.colors(container = if (selected) TvColors.Surface0 else androidx.compose.ui.graphics.Color.Transparent),
    border = TvFocus.border(shape),
    scale = TvFocus.scale(),
  ) {
    Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(
        label,
        fontSize = 16.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected || LocalContentColor.current == TvColors.Base) LocalContentColor.current else TvColors.Subtext,
        modifier = Modifier.weight(1f),
      )
      // Not colour alone: the chosen group also carries an arrow toward its rows.
      if (selected) Text("›", fontSize = 20.sp, color = if (LocalContentColor.current == TvColors.Base) TvColors.MauveDeep else TvColors.Mauve)
    }
  }
}

/** One setting: name and a line of explanation, the value in a pill, an arrow where OK opens a choice. */
@Composable
private fun TvSettingRow(
  title: String,
  note: String,
  value: String? = null,
  arrow: Boolean = false,
  onLeft: FocusRequester,
  modifier: Modifier = Modifier,
  onClick: () -> Unit = {},
) {
  val shape = RoundedCornerShape(12.dp)
  Surface(
    onClick = onClick,
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 68.dp)
      .focusProperties { left = onLeft }
      .semantics {
        contentDescription = title
        if (value != null) stateDescription = value
      },
    shape = ClickableShape(12),
    colors = TvFocus.colors(container = TvColors.Mantle),
    border = TvFocus.border(shape),
    scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
  ) {
    val focusedLook = LocalContentColor.current == TvColors.Base
    Row(
      Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(note, fontSize = 14.sp, color = if (focusedLook) TvColors.Surface1 else TvColors.Subtext, maxLines = 2, overflow = TextOverflow.Ellipsis)
      }
      if (value != null) {
        Text(
          value,
          fontSize = 15.sp,
          color = if (focusedLook) TvColors.Text else TvColors.Text,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (focusedLook) TvColors.Base else TvColors.Surface0)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        )
      }
      if (arrow) Text("›", fontSize = 22.sp, color = if (focusedLook) TvColors.Base else TvColors.Subtext)
    }
  }
}

@Composable
private fun TvSheetPanel(
  sheet: TvSheet,
  lyricsSources: List<TvLyricsSource>,
  onToggleLyrics: (String, Boolean) -> Unit,
  onCancel: () -> Unit,
) {
  val first = remember { FocusRequester() }
  LaunchedEffect(sheet) { focusWhenReady(first) }
  Column(
    Modifier
      .width(360.dp)
      .fillMaxHeight()
      .background(TvColors.Mantle)
      .padding(horizontal = 24.dp, vertical = 32.dp)
      .focusGroup(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    when (sheet) {
      is TvSheet.Choice -> {
        Text(sheet.title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = TvColors.Text, modifier = Modifier.padding(bottom = 12.dp).semantics { heading() })
        val startAt = sheet.choices.indexOfFirst { it.id == sheet.current }.coerceAtLeast(0)
        sheet.choices.forEachIndexed { i, choice ->
          TvSheetOption(
            label = choice.label,
            note = choice.note,
            checked = choice.id == sheet.current,
            modifier = if (i == startAt) Modifier.focusRequester(first) else Modifier,
          ) { sheet.onPick(choice.id) }
        }
      }
      is TvSheet.Toggles -> {
        Text(sheet.title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = TvColors.Text, modifier = Modifier.semantics { heading() })
        Text(sheet.note, fontSize = 14.sp, color = TvColors.Subtext, modifier = Modifier.padding(bottom = 12.dp))
        var rank = 0
        lyricsSources.forEachIndexed { i, source ->
          if (source.enabled) rank++
          TvSheetToggle(
            label = lyricsSourceName(source.id),
            note = lyricsSourceNote(source.id),
            on = source.enabled,
            // Its place in the order the sources are asked in, counting only those that are on.
            rank = if (source.enabled) rank else null,
            modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
          ) { onToggleLyrics(source.id, !source.enabled) }
        }
      }
      is TvSheet.Confirm -> {
        Text(sheet.title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = TvColors.Text, modifier = Modifier.semantics { heading() })
        Text(sheet.text, fontSize = 15.sp, color = TvColors.Subtext, modifier = Modifier.padding(bottom = 16.dp))
        // The safe choice gets the first focus.
        TvSheetOption(TvText.cancel, null, checked = false, modifier = Modifier.focusRequester(first), onClick = onCancel)
        TvSheetOption(sheet.action, null, checked = false, onClick = sheet.onConfirm)
      }
    }
  }
}

@Composable
private fun TvSheetOption(label: String, note: String?, checked: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
  val shape = RoundedCornerShape(10.dp)
  Surface(
    onClick = onClick,
    modifier = modifier.fillMaxWidth().heightIn(min = 52.dp).semantics {
      contentDescription = label
      stateDescription = if (checked) TvText.chosen else ""
    },
    shape = ClickableShape(10),
    colors = TvFocus.colors(container = TvColors.Surface0),
    border = TvFocus.border(shape),
    scale = TvFocus.scale(),
  ) {
    val focusedLook = LocalContentColor.current == TvColors.Base
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, fontSize = 16.sp, fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium)
        if (note != null) Text(note, fontSize = 13.sp, color = if (focusedLook) TvColors.Surface1 else TvColors.Subtext)
      }
      if (checked) TvIcon(TvIconPaths.Check, tint = if (focusedLook) TvColors.MauveDeep else TvColors.Mauve, size = 20.dp)
    }
  }
}

/** A source with a switch; [rank] is its place among the sources that are on. */
@Composable
private fun TvSheetToggle(label: String, note: String, on: Boolean, rank: Int?, modifier: Modifier = Modifier, onClick: () -> Unit) {
  val shape = RoundedCornerShape(10.dp)
  Surface(
    onClick = onClick,
    modifier = modifier.fillMaxWidth().heightIn(min = 60.dp).semantics {
      contentDescription = label
      stateDescription = if (on) TvText.on else TvText.off
    },
    shape = ClickableShape(10),
    colors = TvFocus.colors(container = TvColors.Surface0),
    border = TvFocus.border(shape),
    scale = TvFocus.scale(),
  ) {
    val focusedLook = LocalContentColor.current == TvColors.Base
    Row(
      Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        rank?.let { "$it." } ?: "–",
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (focusedLook) TvColors.Surface1 else TvColors.Subtext,
        modifier = Modifier.width(22.dp),
      )
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(note, fontSize = 13.sp, color = if (focusedLook) TvColors.Surface1 else TvColors.Subtext)
      }
      TvSwitch(on, focusedLook)
    }
  }
}

/** The switch: a track with a knob; on is Mauve with the knob on the right. */
@Composable
private fun TvSwitch(on: Boolean, focusedLook: Boolean) {
  Box(
    Modifier
      .width(44.dp)
      .height(24.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(if (on) (if (focusedLook) TvColors.MauveDeep else TvColors.Mauve) else TvColors.Surface1)
      .padding(3.dp),
    contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
  ) {
    Box(Modifier.width(18.dp).height(18.dp).clip(RoundedCornerShape(9.dp)).background(if (on) TvColors.Base else TvColors.Text))
  }
}
