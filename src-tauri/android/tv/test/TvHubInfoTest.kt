package dev.psysonic.player

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Settings › Hub › "What is the hub?" (Frank, 05.12.2026, draft C): a panel that explains the
 * hub and shows where to get it, as an address and as a QR code for the phone. The hub lives
 * in the Psysonic organisation now.
 */
class TvHubInfoTest {
  @Test fun theGuideIsTheHubRepositoryOfTheOrganisation() {
    assertEquals("https://github.com/Psysonic/psysonic-hub", TvRules.HUB_GUIDE_URL)
    assertEquals("github.com/Psysonic/psysonic-hub", TvRules.HUB_GUIDE_SHOWN)
  }

  @Test fun theQrCodeReadsAsTheGuide() {
    val rows = TvQr.matrix(TvRules.HUB_GUIDE_URL)
    assertTrue("no QR code", rows.isNotEmpty())
    assertEquals(TvRules.HUB_GUIDE_URL, read(rows))
  }

  @Test fun theQrCodeStillReadsWithThePInTheMiddle() {
    val rows = TvQr.matrix(TvRules.HUB_GUIDE_URL)
    val box = TvQr.logoBox(rows.size)
    // The logo's calm ground: every module under it is light.
    val covered = rows.mapIndexed { y, row -> BooleanArray(row.size) { x -> row[x] && !(y in box && x in box) } }
    assertEquals(TvRules.HUB_GUIDE_URL, read(covered))
  }

  @Test fun theLogoStaysSmallAndOffTheFinderPatterns() {
    val size = TvQr.matrix(TvRules.HUB_GUIDE_URL).size
    val box = TvQr.logoBox(size)
    val share = (box.count() * box.count()).toDouble() / (size * size)
    assertTrue("logo covers $share", share in 0.08..0.20)
    assertTrue(box.first >= 8 && box.last <= size - 9)
  }

  @Test fun theQrCodeIsSquare() {
    val rows = TvQr.matrix(TvRules.HUB_GUIDE_URL)
    assertTrue(rows.isNotEmpty() && rows.all { it.size == rows.size })
  }

  /** Draws the modules 4 px each with a 4-module quiet zone, as the screen shows it, and reads it back. */
  private fun read(rows: List<BooleanArray>): String {
    val scale = 4
    val quiet = 4
    val side = (rows.size + 2 * quiet) * scale
    val pixels = IntArray(side * side) { 0xFFFFFFFF.toInt() }
    for (y in rows.indices) for (x in rows[y].indices) if (rows[y][x]) {
      for (dy in 0 until scale) for (dx in 0 until scale) {
        pixels[((y + quiet) * scale + dy) * side + (x + quiet) * scale + dx] = 0xFF000000.toInt()
      }
    }
    val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(side, side, pixels)))
    return QRCodeReader().decode(bitmap).text
  }
}
