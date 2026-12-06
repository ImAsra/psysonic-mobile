package dev.psysonic.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import org.json.JSONObject

// ── Source (Frank's draft B, 04.12.2026): a chip on the start page, a panel on the right with
// the libraries ticked, as the phone's source sheet. The selection lives in the shared store.

data class TvFolder(val id: String, val name: String)

/** One browsed server's libraries. */
data class TvSourceGroup(
  val serverId: String,
  val serverLabel: String,
  val folders: List<TvFolder>,
  /** Picked libraries; empty = all. */
  val selected: List<String>,
  /** What the screens filter by; empty = all. */
  val scope: List<String>,
) {
  fun isOn(id: String) = selected.isEmpty() || id in selected
  val allOn get() = selected.isEmpty()
}

data class TvSourceServer(val id: String, val label: String, val included: Boolean)

data class TvSource(
  val activeServerId: String,
  val servers: List<TvSourceServer>,
  /** One per browsed server, the active one first. */
  val groups: List<TvSourceGroup>,
) {
  /** "Musik, Hörbücher", "Alle Bibliotheken" or, with several servers, their names. */
  val summary: String get() {
    if (groups.size > 1) return groups.joinToString(" + ") { it.serverLabel }
    val g = groups.firstOrNull() ?: return TvText.allLibraries
    return if (g.allOn) TvText.allLibraries else g.folders.filter { it.id in g.selected }.joinToString(", ") { it.name }
  }

  /** Worth a chip: more than one server saved, or a server with more than one library. */
  val worthShowing get() = servers.size > 1 || groups.any { it.folders.size > 1 }

  /** Changes whenever what the screens show changes. */
  val key get() = groups.joinToString(";") { g -> g.serverId + "=" + g.scope.joinToString(",") }

  companion object {
    private fun strings(a: org.json.JSONArray?) = List(a?.length() ?: 0) { a!!.optString(it) }

    fun of(o: Any?): TvSource? {
      val j = o as? JSONObject ?: return null
      return TvSource(
        activeServerId = j.optString("activeServerId"),
        servers = j.optJSONArray("servers").mapObjects { TvSourceServer(it.optString("id"), it.optString("label"), it.optBoolean("included")) },
        groups = j.optJSONArray("groups").mapObjects { g ->
          TvSourceGroup(
            serverId = g.optString("serverId"),
            serverLabel = g.optString("serverLabel"),
            folders = g.optJSONArray("folders").mapObjects { TvFolder(it.optString("id"), it.optString("name")) },
            selected = strings(g.optJSONArray("selected")),
            scope = strings(g.optJSONArray("scope")),
          )
        },
      )
    }
  }
}

/** The start page's chip: what is browsed now; OK opens the panel. */
@Composable
fun TvSourceChip(source: TvSource, modifier: Modifier, onClick: () -> Unit) {
  val shape = RoundedCornerShape(16.dp)
  val line = "${TvText.source}: ${source.summary}"
  Surface(
    onClick = onClick,
    modifier = modifier.height(32.dp).speaks(line),
    shape = ClickableShape(16),
    colors = TvFocus.colors(container = TvColors.Surface0),
    border = TvFocus.border(shape),
    scale = TvFocus.scale(),
  ) {
    Row(Modifier.fillMaxHeight().silent().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
      TvLabel(line, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

/**
 * The panel on the right: with several servers saved first the servers (ticked = browsed),
 * then per browsed server "all libraries" and each library with its tick. Back closes it.
 */
@Composable
fun TvSourcePanel(
  source: TvSource,
  onServer: (serverId: String, included: Boolean) -> Unit,
  onToggle: (serverId: String, libraryId: String) -> Unit,
  onAll: (serverId: String) -> Unit,
  onAddServer: () -> Unit,
  onClose: () -> Unit,
) {
  BackHandler(onBack = onClose)
  val first = remember { FocusRequester() }
  LaunchedEffect(Unit) { focusWhenReady(first) }
  Box(Modifier.fillMaxSize().background(TvColors.Crust.copy(alpha = 0.6f))) {
    Column(
      Modifier.align(Alignment.CenterEnd).width(340.dp).fillMaxHeight().background(TvColors.Mantle)
        .padding(start = 22.dp, end = 22.dp, top = 22.dp)
        .tvModalPanel(),
    ) {
      TvLabel(TvText.source, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = TvFonts.Display, color = TvColors.Text, modifier = Modifier.semantics { heading() })
      LazyColumn(contentPadding = PaddingValues(top = 6.dp, bottom = 27.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        var firstTaken = false
        fun firstModifier(): Modifier = if (!firstTaken) { firstTaken = true; Modifier.focusRequester(first) } else Modifier
        if (source.servers.size > 1) {
          item(key = "servers-head") { TvPanelHead(TvText.servers) }
          val serverRows = source.servers
          itemsIndexed(serverRows, key = { _, sv -> "server:" + sv.id }) { i, sv ->
            TvTickRow(
              sv.label, if (sv.included) TvText.on else TvText.off, on = sv.included,
              modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
              onClick = { onServer(sv.id, !sv.included) },
            )
          }
          firstTaken = true
        }
        source.groups.forEach { g ->
          item(key = "head:" + g.serverId) { TvPanelHead("${TvText.libraries} · ${g.serverLabel}") }
          val allModifier = firstModifier()
          item(key = "all:" + g.serverId) {
            TvTickRow(TvText.allLibraries, TvText.libraryCount(g.folders.size), on = g.allOn, modifier = allModifier, onClick = { onAll(g.serverId) })
          }
          itemsIndexed(g.folders, key = { _, f -> "lib:" + g.serverId + ":" + f.id }) { _, folder ->
            val on = g.isOn(folder.id)
            TvTickRow(folder.name, if (on) TvText.on else TvText.off, on = on, modifier = Modifier, onClick = { onToggle(g.serverId, folder.id) })
          }
        }
        item(key = "add") { TvAddServerRow(onAddServer) }
      }
    }
  }
}

@Composable
private fun TvPanelHead(text: String) {
  TvLabel(
    text.uppercase(),
    fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp, color = TvColors.Mauve,
    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp).semantics { heading() },
  )
}

@Composable
private fun TvAddServerRow(onClick: () -> Unit) {
  val shape = RoundedCornerShape(10.dp)
  Surface(
    onClick = onClick,
    modifier = Modifier.padding(top = 10.dp).fillMaxWidth().height(44.dp).speaks(TvText.addServer),
    shape = ClickableShape(10),
    colors = TvFocus.colors(container = TvColors.Surface0),
    border = TvFocus.border(shape),
    scale = TvFocus.scale(),
  ) {
    Row(Modifier.fillMaxSize().silent().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
      TvLabel("+  ${TvText.addServer}", fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
  }
}

@Composable
private fun TvTickRow(name: String, note: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
  val shape = RoundedCornerShape(10.dp)
  Surface(
    onClick = onClick,
    // A real checkbox: TalkBack says "checked"/"not checked" itself, so an "on"/"off" note is not read twice.
    modifier = modifier.fillMaxWidth().height(48.dp)
      .speaks(TvRules.spoken(name, note.takeUnless { it == TvText.on || it == TvText.off })) {
        role = Role.Checkbox
        toggleableState = ToggleableState(on)
      },
    shape = ClickableShape(10),
    colors = TvFocus.colors(container = TvColors.Base),
    border = TvFocus.border(shape),
    scale = TvFocus.scale(),
  ) {
    val focusedLook = LocalContentColor.current == TvColors.Base
    Row(Modifier.fillMaxSize().silent().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Column(Modifier.weight(1f)) {
        TvLabel(name, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        TvLabel(note, fontSize = 11.sp, color = if (focusedLook) TvColors.Surface1 else TvColors.Overlay2)
      }
      // The tick: filled with a check when on, an empty ring when off (not colour alone).
      val ring = if (focusedLook) TvColors.Base else TvColors.Surface1
      Box(
        Modifier.size(22.dp).let {
          if (on) it.background(TvColors.Mauve, CircleShape) else it.border(2.dp, ring, CircleShape)
        },
        contentAlignment = Alignment.Center,
      ) {
        if (on) TvIcon(TvIconPaths.Check, TvColors.Crust, size = 14.dp)
      }
    }
  }
}
