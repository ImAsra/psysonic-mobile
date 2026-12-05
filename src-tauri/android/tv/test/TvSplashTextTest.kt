package dev.psysonic.player

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * The splash shows the motto, the same in every language, and announces the localized
 * "starting" text to a screen reader. Both come from the TV resources (tv/res), which
 * patch-gen copies into the app module's res folder; Gradle runs unit tests there.
 */
class TvSplashTextTest {
  private val res = File("src/main/res")

  private fun strings(folder: String): Map<String, Element> {
    val file = File(res, "$folder/tv_strings.xml")
    if (!file.exists()) return emptyMap()
    val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
    val nodes = doc.getElementsByTagName("string")
    return (0 until nodes.length).map { nodes.item(it) as Element }.associateBy { it.getAttribute("name") }
  }

  @Test fun theMottoIsEnglishAndNotTranslatable() {
    val motto = strings("values")["tv_motto"]
    assertEquals("Unleash Your Music", motto?.textContent)
    assertEquals("false", motto?.getAttribute("translatable"))
  }

  @Test fun noLanguageOverridesTheMotto() {
    val localized = res.listFiles { f -> f.isDirectory && f.name.startsWith("values-") }.orEmpty()
    for (folder in localized) assertFalse(folder.name, strings(folder.name).containsKey("tv_motto"))
  }

  @Test fun theStartingTextExistsInEnglishAndGerman() {
    assertEquals("Psysonic is starting …", strings("values")["tv_starting"]?.textContent)
    assertEquals("Psysonic startet …", strings("values-de")["tv_starting"]?.textContent)
  }

  @Test fun theSpokenTextPrefersTheWebSideAndFallsBackToTheResource() {
    assertEquals("Psysonic avvia …", TvRules.orFallback("Psysonic avvia …", "Psysonic is starting …"))
    assertEquals("Psysonic is starting …", TvRules.orFallback("", "Psysonic is starting …"))
    assertTrue(TvRules.orFallback("  ", "x") == "x")
  }
}
