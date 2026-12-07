package dev.psysonic.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import kotlinx.coroutines.launch

/**
 * Settings › Personalisierung › Seitenleiste (07.12.2026, as on Google TV itself): OK
 * switches an entry on or off; a long OK picks it up, Up and Down move it, OK puts it down.
 */
@Composable
internal fun TvRailCustomizer(first: FocusRequester) {
  val layout by TvLook.rail.collectAsState()
  var lifted by remember { mutableStateOf<TvPage?>(null) }
  // Back puts a picked-up entry down where it is; the sheet stays open.
  BackHandler(enabled = lifted != null) { lifted = null }

  TvLabel(TvText.railRow, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = TvFonts.Display, color = TvColors.Text, modifier = Modifier.semantics { heading() })
  TvLabel(TvText.railRowNote, fontSize = 14.sp, color = TvColors.Subtext, modifier = Modifier.padding(bottom = 8.dp))
  layout.order.forEachIndexed { i, page ->
    key(page) {
      TvRailCustomRow(
        page = page,
        on = page !in layout.hidden,
        lifted = lifted == page,
        place = i + 1,
        total = layout.order.size,
        modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
        onOk = {
          if (lifted == page) {
            lifted = null
          } else {
            // Lucky Mix does not count as the last one shown: the server may not have AudioMuse.
            TvLook.setRail(TvLook.rail.value.toggle(page, lucky = false))
          }
        },
        onLift = { lifted = page },
        onMove = { by -> TvLook.setRail(TvLook.rail.value.move(page, by)) },
      )
    }
  }
  Row(
    Modifier.padding(top = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    TvIcon(TvIconPaths.UpDown, tint = TvColors.Mauve, size = 16.dp)
    TvLabel(TvText.railTip, fontSize = 13.sp, color = TvColors.Text)
  }
  TvLabel(TvText.railAlways(listOf(TvText.search, TvText.settings, TvText.nowPlaying)), fontSize = 13.sp, color = TvColors.Subtext)
}

@Composable
private fun TvRailCustomRow(
  page: TvPage,
  on: Boolean,
  lifted: Boolean,
  place: Int,
  total: Int,
  modifier: Modifier,
  onOk: () -> Unit,
  onLift: () -> Unit,
  onMove: (Int) -> Unit,
) {
  val shape = RoundedCornerShape(10.dp)
  val bring = remember { BringIntoViewRequester() }
  val scope = rememberCoroutineScope()
  Surface(
    onClick = onOk,
    onLongClick = onLift,
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 40.dp)
      .bringIntoViewRequester(bring)
      // Picked up, Up and Down move the entry and the focus stays on it; Left and Right do nothing.
      .onPreviewKeyEvent { e ->
        if (!lifted) return@onPreviewKeyEvent false
        val by = when (e.key) {
          Key.DirectionUp -> -1
          Key.DirectionDown -> 1
          Key.DirectionLeft, Key.DirectionRight -> 0
          else -> return@onPreviewKeyEvent false
        }
        if (e.type == KeyEventType.KeyDown && by != 0) {
          onMove(by)
          scope.launch { bring.bringIntoView() }
        }
        true
      }
      // A real switch; picked up, TalkBack says the place and how to move it, at every step.
      .speaks(page.label, if (lifted) "${TvText.railPlace(place, total)}. ${TvText.railMoving}" else null) {
        role = Role.Switch
        toggleableState = ToggleableState(on)
        if (lifted) liveRegion = LiveRegionMode.Polite
      },
    shape = ClickableShape(10),
    colors = TvFocus.colors(container = TvColors.Surface0),
    border = TvFocus.border(shape),
    scale = TvFocus.scale(),
  ) {
    val focusedLook = LocalContentColor.current == TvColors.Base
    // An entry that is off is dimmed (still readable, 4.5:1 and more); the switch says it as
    // well, not the colour alone.
    val tint = when {
      on -> LocalContentColor.current
      focusedLook -> TvColors.Surface1
      else -> TvColors.Subtext
    }
    Row(
      Modifier.fillMaxWidth().silent().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (lifted) {
        Box(Modifier.size(22.dp).background(TvColors.Mauve, CircleShape), contentAlignment = Alignment.Center) {
          TvIcon(TvIconPaths.UpDown, tint = TvColors.Base, size = 13.dp)
        }
      }
      TvIcon(page.icon, tint = tint, size = 16.dp)
      Column(Modifier.weight(1f)) {
        TvLabel(page.label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = tint, maxLines = 1)
        if (lifted) TvLabel(TvText.railMoving, fontSize = 12.sp, lineHeight = 15.sp, color = if (focusedLook) TvColors.MauveDeep else TvColors.Mauve)
      }
      if (!lifted) TvSwitch(on, focusedLook)
    }
  }
}
