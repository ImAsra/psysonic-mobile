package dev.psysonic.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
  /** Transitions: the choice stays open, crossfade adds its length below. */
  object Transition : TvSheet()
  /** The player's "Mehr": the sound settings with their values, each opening its choice. */
  class More(val rows: List<TvChoice>, val onOpen: (String) -> Unit) : TvSheet()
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

/** The playback settings as the settings page shows them (web side `tvAudioSettings`). */
data class TvPlaybackSettings(
  val transition: String,
  val crossfadeSecs: Int,
  val levelling: String,
  val eqEnabled: Boolean,
  val eqPreset: String?,
  val eqPresets: List<String>,
)

private fun playbackSettingsOf(o: JSONObject?): TvPlaybackSettings? {
  if (o == null || !o.has("transition")) return null
  val presets = o.optJSONArray("eqPresets")
  return TvPlaybackSettings(
    transition = o.optString("transition", "off"),
    crossfadeSecs = o.optDouble("crossfadeSecs", 3.0).toInt(),
    levelling = o.optString("levelling", "off"),
    eqEnabled = o.optBoolean("eqEnabled"),
    eqPreset = if (o.isNull("eqPreset")) null else o.optString("eqPreset").ifEmpty { null },
    eqPresets = if (presets == null) emptyList() else List(presets.length()) { presets.getString(it) },
  )
}

private val transitionChoices = listOf(
  TvChoice("off", TvText.transitionOff, TvText.transitionOffNote),
  TvChoice("gapless", TvText.transitionGapless, TvText.transitionGaplessNote),
  TvChoice("crossfade", TvText.transitionCrossfade, TvText.transitionCrossfadeNote),
  TvChoice("autodj", TvText.transitionAutodj, TvText.transitionAutodjNote),
)

private val levellingChoices = listOf(
  TvChoice("off", TvText.levellingOff, TvText.levellingOffNote),
  TvChoice("track", TvText.levellingTrack, TvText.levellingTrackNote),
  TvChoice("album", TvText.levellingAlbum, TvText.levellingAlbumNote),
  TvChoice("auto", TvText.levellingAuto, TvText.levellingAutoNote),
)

private fun transitionValue(p: TvPlaybackSettings) = when (p.transition) {
  "gapless" -> TvText.transitionGapless
  "autodj" -> TvText.transitionAutodj
  "crossfade" -> "${TvText.transitionCrossfade} · ${p.crossfadeSecs} ${TvText.seconds}"
  else -> TvText.transitionOff
}

private fun levellingValue(p: TvPlaybackSettings) =
  levellingChoices.firstOrNull { it.id == p.levelling }?.label ?: TvText.levellingOff

private fun eqValue(p: TvPlaybackSettings) = if (p.eqEnabled) p.eqPreset ?: TvText.eqCustom else TvText.eqOff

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
  var playback by remember { mutableStateOf<TvPlaybackSettings?>(null) }
  val rowsFocus = remember { FocusRequester() }
  val groupsEntry = remember { FocusRequester() }
  var returnTo by remember { mutableStateOf<FocusRequester?>(null) }

  /** Takes a `settings` answer: the page shows it, the queue plays by it. */
  fun take(answer: JSONObject?) {
    if (answer == null) return
    lyricsSourcesOf(answer)?.let { lyricsSources = it }
    playbackSettingsOf(answer)?.let { playback = it }
    TvPlayer.applySettings(answer)
  }

  /** A playback setting changed: shown at once, then sent to the web side. */
  fun change(call: String, args: JSONObject, optimistic: (TvPlaybackSettings) -> TvPlaybackSettings) {
    playback = playback?.let(optimistic)
    scope.launch { take(runCatching { web.call(call, args) as? JSONObject }.getOrNull()) }
  }

  LaunchedEffect(Unit) {
    val answer = runCatching { web.call("settings") as? JSONObject }.getOrNull()
    take(answer)
    if (lyricsSources == null) lyricsSources = emptyList()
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
              val p = playback
              val transitionFocus = remember { FocusRequester() }
              val levellingFocus = remember { FocusRequester() }
              val eqFocus = remember { FocusRequester() }
              TvSettingRow(
                TvText.transitionRow, TvText.transitionRowNote,
                value = p?.let(::transitionValue) ?: TvText.loading, arrow = true, onLeft = groupsEntry,
                modifier = Modifier.focusRequester(transitionFocus),
              ) {
                if (p == null) return@TvSettingRow
                returnTo = transitionFocus
                sheet = TvSheet.Transition
              }
              TvSettingRow(
                TvText.levellingRow, TvText.levellingRowNote,
                value = p?.let(::levellingValue) ?: TvText.loading, arrow = true, onLeft = groupsEntry,
                modifier = Modifier.focusRequester(levellingFocus),
              ) {
                if (p == null) return@TvSettingRow
                returnTo = levellingFocus
                sheet = TvSheet.Choice(TvText.levellingRow, levellingChoices, p.levelling) { id ->
                  change("setLevelling", JSONObject().put("mode", id)) { it.copy(levelling = id) }
                  closeSheet()
                }
              }
              TvSettingRow(
                TvText.eqRow, TvText.eqRowNote,
                value = p?.let(::eqValue) ?: TvText.loading, arrow = true, onLeft = groupsEntry,
                modifier = Modifier.focusRequester(eqFocus),
              ) {
                if (p == null) return@TvSettingRow
                returnTo = eqFocus
                val choices = listOf(TvChoice("", TvText.eqOff, TvText.eqOffNote)) +
                  p.eqPresets.map { TvChoice(it, it, "") }
                val current = if (p.eqEnabled) p.eqPreset.orEmpty() else ""
                sheet = TvSheet.Choice(TvText.eqRow, choices, current) { id ->
                  if (id.isEmpty()) change("setEq", JSONObject().put("enabled", false)) { it.copy(eqEnabled = false) }
                  else change("setEq", JSONObject().put("preset", id).put("enabled", true)) { it.copy(eqEnabled = true, eqPreset = id) }
                  closeSheet()
                }
              }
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
          playback = playback,
          onTransition = { mode, secs ->
            change("setTransition", JSONObject().put("mode", mode).put("secs", secs)) {
              it.copy(transition = mode, crossfadeSecs = secs)
            }
          },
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

/**
 * The player's "Mehr" (draft B, 03.12.2026): transitions, equalizer and levelling over the
 * player, the same choices as on the settings page. Back goes from a choice to the list,
 * from the list to the player ([onClose]).
 */
@Composable
fun TvSoundSheet(web: TvWeb, onClose: () -> Unit) {
  val scope = rememberCoroutineScope()
  var playback by remember { mutableStateOf<TvPlaybackSettings?>(null) }

  fun take(answer: JSONObject?) {
    if (answer == null) return
    playbackSettingsOf(answer)?.let { playback = it }
    TvPlayer.applySettings(answer)
  }

  fun change(call: String, args: JSONObject, optimistic: (TvPlaybackSettings) -> TvPlaybackSettings) {
    playback = playback?.let(optimistic)
    scope.launch { take(runCatching { web.call(call, args) as? JSONObject }.getOrNull()) }
  }

  LaunchedEffect(Unit) { take(runCatching { web.call("settings") as? JSONObject }.getOrNull()) }

  var open by remember { mutableStateOf<String?>(null) }
  BackHandler { if (open != null) open = null else onClose() }

  val p = playback
  // Kept while nothing changes, so the focus does not jump back to the first row.
  val sheet: TvSheet? = remember(open, p) { when {
    p == null -> null
    open == "transition" -> TvSheet.Transition
    open == "levelling" -> TvSheet.Choice(TvText.levellingRow, levellingChoices, p.levelling) { id ->
      change("setLevelling", JSONObject().put("mode", id)) { it.copy(levelling = id) }
      open = null
    }
    open == "eq" -> {
      val choices = listOf(TvChoice("", TvText.eqOff, TvText.eqOffNote)) + p.eqPresets.map { TvChoice(it, it, "") }
      TvSheet.Choice(TvText.eqRow, choices, if (p.eqEnabled) p.eqPreset.orEmpty() else "") { id ->
        if (id.isEmpty()) change("setEq", JSONObject().put("enabled", false)) { it.copy(eqEnabled = false) }
        else change("setEq", JSONObject().put("preset", id).put("enabled", true)) { it.copy(eqEnabled = true, eqPreset = id) }
        open = null
      }
    }
    else -> TvSheet.More(
      listOf(
        TvChoice("transition", TvText.transitionRow, transitionValue(p)),
        TvChoice("eq", TvText.eqRow, eqValue(p)),
        TvChoice("levelling", TvText.levellingRow, levellingValue(p)),
      ),
    ) { open = it }
  } }

  Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().background(TvColors.Crust.copy(alpha = 0.6f)))
    if (sheet != null) {
      Box(Modifier.align(Alignment.CenterEnd)) {
        TvSheetPanel(
          sheet,
          lyricsSources = emptyList(),
          playback = p,
          onTransition = { mode, secs ->
            change("setTransition", JSONObject().put("mode", mode).put("secs", secs)) {
              it.copy(transition = mode, crossfadeSecs = secs)
            }
          },
          onToggleLyrics = { _, _ -> },
          onCancel = { open = null },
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
  playback: TvPlaybackSettings?,
  onTransition: (String, Int) -> Unit,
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
      // The equalizer's presets are longer than the screen: the focus scrolls them along.
      .verticalScroll(rememberScrollState())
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
            note = choice.note.ifEmpty { null },
            checked = choice.id == sheet.current,
            modifier = if (i == startAt) Modifier.focusRequester(first) else Modifier,
          ) { sheet.onPick(choice.id) }
        }
      }
      is TvSheet.More -> {
        Text(TvText.more, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = TvColors.Text, modifier = Modifier.padding(bottom = 12.dp).semantics { heading() })
        sheet.rows.forEachIndexed { i, row ->
          TvSheetOption(
            label = row.label,
            note = row.note,
            checked = false,
            modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
          ) { sheet.onOpen(row.id) }
        }
      }
      is TvSheet.Transition -> {
        Text(TvText.transitionRow, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = TvColors.Text, modifier = Modifier.padding(bottom = 12.dp).semantics { heading() })
        val p = playback
        if (p != null) {
          val startAt = transitionChoices.indexOfFirst { it.id == p.transition }.coerceAtLeast(0)
          transitionChoices.forEachIndexed { i, choice ->
            TvSheetOption(
              label = choice.label,
              note = choice.note,
              checked = choice.id == p.transition,
              modifier = if (i == startAt) Modifier.focusRequester(first) else Modifier,
            ) { onTransition(choice.id, p.crossfadeSecs) }
          }
          if (p.transition == "crossfade") {
            TvSheetStepper(
              label = TvText.crossfadeLength,
              value = "${p.crossfadeSecs} ${TvText.seconds}",
              modifier = Modifier.padding(top = 8.dp),
              onLower = { if (p.crossfadeSecs > 1) onTransition("crossfade", p.crossfadeSecs - 1) },
              onRaise = { if (p.crossfadeSecs < 12) onTransition("crossfade", p.crossfadeSecs + 1) },
            )
          }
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

/** A number set with Left and Right while focused (the crossfade length); OK does nothing. */
@Composable
private fun TvSheetStepper(label: String, value: String, modifier: Modifier = Modifier, onLower: () -> Unit, onRaise: () -> Unit) {
  val shape = RoundedCornerShape(10.dp)
  Surface(
    onClick = {},
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 56.dp)
      .onPreviewKeyEvent { e ->
        val step = when (e.key) {
          Key.DirectionLeft -> onLower
          Key.DirectionRight -> onRaise
          else -> return@onPreviewKeyEvent false
        }
        if (e.type == KeyEventType.KeyDown) step()
        true
      }
      .semantics {
        contentDescription = label
        stateDescription = value
      },
    shape = ClickableShape(10),
    colors = TvFocus.colors(container = TvColors.Surface0),
    border = TvFocus.border(shape),
    scale = TvFocus.scale(),
  ) {
    val focusedLook = LocalContentColor.current == TvColors.Base
    val arrows = if (focusedLook) TvColors.MauveDeep else TvColors.Subtext
    Row(
      Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
      Text("‹", fontSize = 22.sp, color = arrows)
      Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(52.dp), textAlign = TextAlign.Center)
      Text("›", fontSize = 22.sp, color = arrows)
    }
  }
}
