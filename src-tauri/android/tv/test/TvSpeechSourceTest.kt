package dev.psysonic.player

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TalkBack reads a plain `contentDescription` or `stateDescription` in the system's voice, so
 * a German app on an English TV was read with an English voice (06.12.2026, measured on the
 * projector: every synthesis request came as the system's locale). App texts go through
 * `speaks` / `spokenLabel` / `TvLabel`, which carry the app's language. Compose semantics
 * need a running UI, so this checks the source for plain descriptions that slipped back in.
 */
class TvSpeechSourceTest {
  private val sources = File("src/main/java/dev/psysonic/player").listFiles { f -> f.name.startsWith("Tv") && f.name.endsWith(".kt") }!!

  private fun lines(pattern: Regex): List<String> = sources.flatMap { f ->
    f.readLines().mapIndexedNotNull { i, line -> if (pattern.containsMatchIn(line)) "${f.name}:${i + 1}" else null }
  }

  @Test
  fun appTextsAreNotPlainContentDescriptions() {
    // Left: images (null or the brand name). The wrapper itself re-sets them with the language.
    val plain = lines(Regex("""contentDescription = (?!null|"Psysonic")""")).map { it.substringBefore(':') }
      .filter { it != "TvFieldSpeech.kt" }
    assertEquals(emptyList<String>(), plain)
  }

  @Test
  fun textFieldsTellTheWrapperTheirLabel() {
    // Compose gives a text field's `contentDescription` to a separate node TalkBack never visits
    // (measured on the projector, 06.12.2026), so each field hands its label to TvFieldSpeech.
    val fields = lines(Regex("""\.fieldLabel\(""")).map { it.substringBefore(':') }
      .filter { it != "TvFieldSpeech.kt" } // where it is defined
    assertEquals(listOf("TvBrowse.kt", "TvLogin.kt"), fields.sorted())
  }

  @Test
  fun theTextFieldLabelsGoThroughTheLanguageWrapper() {
    val native = File("src/main/java/dev/psysonic/player/TvNative.kt").readText()
    assertTrue(native.contains("TvFieldSpeech.install(view)"))
  }

  @Test
  fun languageNamesAreSpokenInTheirOwnLanguage() {
    val settings = File("src/main/java/dev/psysonic/player/TvSettings.kt").readText()
    assertTrue(settings.contains("TvChoice(code, name, \"\", labelLanguage = code)"))
    assertTrue(settings.contains("lang = labelLanguage ?: TvText.language"))
  }

  @Test
  fun plainStatesAreOnlyNumbersAndTimes() {
    // The seek bar's time and the two steppers' values ("2 GB", "6 s") read the same in every language.
    val states = lines(Regex("""stateDescription = """)).map { it.substringBefore(':') }
    assertEquals(listOf("TvNowPlaying.kt", "TvSettings.kt", "TvSettings.kt"), states.sorted())
  }

  @Test
  fun theScreensUseTheLabelThatCarriesTheLanguage() {
    // Only the lyrics keep tv-material3's Text: they are in the song's language.
    val direct = lines(Regex("""(?<![A-Za-z_.])Text\(""")).map { it.substringBefore(':') }
    assertEquals(listOf("TvNowPlaying.kt", "TvSpeech.kt"), direct.sorted())
  }
}
