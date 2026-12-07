package dev.psysonic.player

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Large text (4.9, measured 05.12.2026 on the projector at font size 2.0 with build 1057033):
 * a setting's value pill took the whole row, the title vanished ("Device name") or broke into
 * "Conn / ecte…". The pill now gets at most the title's share. Compose layout needs a running
 * UI, which these JVM tests do not have, so this checks the source; the look on the projector.
 */
class TvSettingRowTest {
  @Test fun theValueNeverTakesTheTitlesPlace() {
    val text = File("src/main/java/dev/psysonic/player/TvSettings.kt").readText()
    val start = text.indexOf("private fun TvSettingRow(")
    val end = text.indexOf("\n@Composable", start)
    val row = text.substring(start, end)
    val value = row.indexOf("value,\n")
    assertTrue(value >= 0)
    assertTrue(row.substring(value).contains(".weight(1f, fill = false)"))
  }
}
