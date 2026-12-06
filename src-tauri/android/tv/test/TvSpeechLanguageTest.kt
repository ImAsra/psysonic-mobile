package dev.psysonic.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvSpeechLanguageTest {

  @Test
  fun theAppLanguageBecomesATagTalkBackKnows() {
    assertEquals("de", TvRules.speechLanguage("de"))
    assertEquals("en", TvRules.speechLanguage(" en "))
    assertEquals("pt-BR", TvRules.speechLanguage("pt_BR"))
    assertEquals("zh-CN", TvRules.speechLanguage("zh-CN"))
  }

  @Test
  fun withoutALanguageTheSystemVoiceStays() {
    assertNull(TvRules.speechLanguage(""))
    assertNull(TvRules.speechLanguage("   "))
    assertNull(TvRules.speechLanguage("!!"))
  }

  @Test
  fun aSpokenTextCarriesTheLanguageOverItsWholeLength() {
    val spoken = tvSpoken("Hot cache, On", lang = "de")
    assertEquals("Hot cache, On", spoken.text)
    val span = spoken.spanStyles.single()
    assertEquals(0, span.start)
    assertEquals(spoken.text.length, span.end)
    assertEquals("de", span.item.localeList?.first()?.toLanguageTag())
  }

  @Test
  fun aLanguageNamedInItsOwnLanguageIsSpokenInIt() {
    // The language list: "Français" in a French voice, whatever the app's language.
    val spoken = tvSpoken("Français", lang = "fr")
    assertEquals("fr", spoken.spanStyles.single().item.localeList?.first()?.toLanguageTag())
  }

  @Test
  fun onlyTextFieldLabelsAreTaggedOnTheWayToTalkBack() {
    assertEquals("de", TvRules.fieldSpeechLanguage(editable = true, lang = "de"))
    assertNull(TvRules.fieldSpeechLanguage(editable = false, lang = "de"))
    assertNull(TvRules.fieldSpeechLanguage(editable = true, lang = ""))
  }

  @Test
  fun aTextFieldIsFoundByWhereItSits() {
    val server = TvRules.FieldPlace("server", 100, 100, 500, 144)
    val user = TvRules.FieldPlace("user", 100, 160, 500, 204)
    val places = listOf(server, user)
    assertEquals("server", TvRules.fieldAt(places, 300, 122))
    assertEquals("user", TvRules.fieldAt(places, 300, 182))
    assertNull(TvRules.fieldAt(places, 300, 150)) // between the two
    assertNull(TvRules.fieldAt(emptyList(), 300, 122))
  }

  @Test
  fun aFieldInsideAnotherWins() {
    val outer = TvRules.FieldPlace("outer", 0, 0, 1000, 1000)
    val inner = TvRules.FieldPlace("inner", 100, 100, 500, 144)
    assertEquals("inner", TvRules.fieldAt(listOf(outer, inner), 300, 122))
  }

  @Test
  fun aSpokenTextWithoutLanguageHasNoSpan() {
    assertTrue(tvSpoken("Hot cache", lang = "").spanStyles.isEmpty())
  }
}
