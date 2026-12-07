package dev.psysonic.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text

/*
 * TalkBack speaks a text in the voice of the system language unless the text itself names
 * its language (a LocaleSpan). The app has its own language, so everything it shows or
 * speaks carries that language; otherwise German texts come in an English voice and back.
 */

/** [text] tagged with the app's language, so TalkBack picks that language's voice. */
fun tvSpoken(text: String, lang: String = TvText.language): AnnotatedString {
  val tag = TvRules.speechLanguage(lang) ?: return AnnotatedString(text)
  return AnnotatedString(text, SpanStyle(localeList = LocaleList(tag)))
}

/**
 * What TalkBack reads for a control, in the app's language. Takes the place of
 * `contentDescription`, which is a plain string and cannot carry a language.
 */
fun SemanticsPropertyReceiver.spokenLabel(value: String, lang: String = TvText.language) {
  text = tvSpoken(value, lang)
}

/**
 * A control that speaks as a whole: [label], then its [state] (on, chosen, the value), all
 * in the app's language. `stateDescription` is a plain string as well, so the state is part
 * of the spoken text. Put [silent] on the control's content, which would only repeat it.
 */
fun Modifier.speaks(
  label: String,
  state: String? = null,
  lang: String = TvText.language,
  more: SemanticsPropertyReceiver.() -> Unit = {},
): Modifier =
  semantics {
    spokenLabel(TvRules.spoken(label, state), lang)
    more()
  }

/** Content of a control that already [speaks]: its texts would be read a second time. */
fun Modifier.silent(): Modifier = clearAndSetSemantics {}

/** The TV's text: tv-material3's `Text`, with the app's language on it for TalkBack. */
@Composable
fun TvLabel(
  text: String,
  modifier: Modifier = Modifier,
  color: Color = Color.Unspecified,
  fontSize: TextUnit = TextUnit.Unspecified,
  fontStyle: FontStyle? = null,
  fontWeight: FontWeight? = null,
  fontFamily: FontFamily? = null,
  letterSpacing: TextUnit = TextUnit.Unspecified,
  textDecoration: TextDecoration? = null,
  textAlign: TextAlign? = null,
  lineHeight: TextUnit = TextUnit.Unspecified,
  overflow: TextOverflow = TextOverflow.Clip,
  softWrap: Boolean = true,
  maxLines: Int = Int.MAX_VALUE,
  minLines: Int = 1,
  onTextLayout: (TextLayoutResult) -> Unit = {},
  style: TextStyle = LocalTextStyle.current,
) {
  Text(
    tvSpoken(text), modifier, color, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing,
    textDecoration, textAlign, lineHeight, overflow, softWrap, maxLines, minLines,
    onTextLayout = onTextLayout, style = style,
  )
}
