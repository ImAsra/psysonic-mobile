package dev.psysonic.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text

/**
 * The album page's "Jetzt läuft" bar (Frank, 06.12.2026, draft B): the music is controlled on
 * the album page itself, the full-screen player is only for looking at.
 */
sealed interface TvNowBar {
  /** This TV plays (or holds a paused song): the buttons drive its own player. */
  data class Here(val title: String, val artist: String, val playing: Boolean) : TvNowBar

  /** Another device of the hub plays: the buttons control it through the hub, the TV stays a remote. */
  data class Elsewhere(val device: String, val title: String, val playing: Boolean) : TvNowBar
}

/**
 * What the bar shows. Another device that plays comes first: the TV's own song is then paused
 * by the hub and only a leftover. No bar while nothing is loaded and nothing plays elsewhere.
 */
fun tvNowBarOf(current: TvSong?, playing: Boolean, playOn: TvPlayOn): TvNowBar? {
  val device = playOn.activeName
  if (device != null) {
    val r = playOn.remote
    return TvNowBar.Elsewhere(device, r?.title.orEmpty(), r?.playing == true)
  }
  if (current == null) return null
  return TvNowBar.Here(current.title, current.artist, playing)
}

/** One action of the bar, for its buttons and what TalkBack says. */
enum class TvNowAction(val hub: String) { Previous("prev"), Toggle("toggle"), Next("next") }

/** The label TalkBack reads: on another device it names the device. */
fun tvNowLabel(bar: TvNowBar, action: TvNowAction, texts: TvNowTexts): String {
  val playing = when (bar) {
    is TvNowBar.Here -> bar.playing
    is TvNowBar.Elsewhere -> bar.playing
  }
  val plain = when (action) {
    TvNowAction.Previous -> texts.previous
    TvNowAction.Toggle -> if (playing) texts.pause else texts.resume
    TvNowAction.Next -> texts.next
  }
  return if (bar is TvNowBar.Elsewhere) texts.onDevice(plain, bar.device) else plain
}

/** The texts the bar needs; [TvText] on the device, fixed strings in the tests. */
class TvNowTexts(
  val previous: String,
  val pause: String,
  val resume: String,
  val next: String,
  val onDevice: (action: String, device: String) -> String,
) {
  companion object {
    val current get() = TvNowTexts(TvText.previous, TvText.pause, TvText.resume, TvText.next, TvText::actionOnDevice)
  }
}

/** The line under the heading: the song here, or which device plays and what. */
fun tvNowLine(bar: TvNowBar, playingOn: (String) -> String): String = when (bar) {
  is TvNowBar.Here -> listOf(bar.title, bar.artist).filter { it.isNotEmpty() }.joinToString(" · ")
  is TvNowBar.Elsewhere -> listOf(playingOn(bar.device), bar.title).filter { it.isNotEmpty() }.joinToString(" · ")
}

/**
 * The bar itself. [right]: where Right goes from its buttons (the track list). [onAction] runs
 * the action here or sends it to the playing device; [onOpenPlayer] only while this TV plays.
 */
@Composable
fun TvNowBarView(
  bar: TvNowBar,
  right: FocusRequester,
  onAction: (TvNowAction) -> Unit,
  onOpenPlayer: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val texts = TvNowTexts.current
  val playing = when (bar) {
    is TvNowBar.Here -> bar.playing
    is TvNowBar.Elsewhere -> bar.playing
  }
  Column(
    modifier
      .fillMaxWidth()
      .background(TvColors.Mantle, RoundedCornerShape(12.dp))
      .padding(horizontal = 10.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(7.dp),
  ) {
    Text(TvText.nowPlaying.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = TvColors.Mauve, letterSpacing = 0.6.sp)
    Text(
      tvNowLine(bar, TvText::playOnPlayingOn),
      fontSize = 11.sp,
      color = TvColors.Text,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      TvRoundButton(tvNowLabel(bar, TvNowAction.Previous, texts), TvIconPaths.SkipBack) { onAction(TvNowAction.Previous) }
      TvPlayerButton(
        tvNowLabel(bar, TvNowAction.Toggle, texts),
        if (playing) TvIconPaths.Pause else TvIconPaths.Play,
        filled = true,
      ) { onAction(TvNowAction.Toggle) }
      val nextModifier = if (bar is TvNowBar.Here) Modifier else Modifier.focusProperties { this.right = right }
      TvRoundButton(tvNowLabel(bar, TvNowAction.Next, texts), TvIconPaths.SkipForward, nextModifier) { onAction(TvNowAction.Next) }
      if (bar is TvNowBar.Here) {
        TvRoundButton(TvText.openPlayer, TvIconPaths.Now, Modifier.focusProperties { this.right = right }, onClick = onOpenPlayer)
      }
    }
  }
}
