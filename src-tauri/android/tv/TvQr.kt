package dev.psysonic.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

/** A QR code as rows of dark (true) and light modules, without the quiet zone. */
object TvQr {
  fun matrix(text: String): List<BooleanArray> {
    val code = Encoder.encode(text, ErrorCorrectionLevel.M, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"))
    val m = code.matrix
    return List(m.height) { y -> BooleanArray(m.width) { x -> m.get(x, y).toInt() == 1 } }
  }

  /** Light modules around the code, as the QR standard asks, so phone cameras find it. */
  const val QUIET_ZONE = 4
}

/** A QR code, dark on white whatever the theme (phone cameras need the contrast). */
@Composable
fun TvQrCode(text: String, size: Dp, description: String, modifier: Modifier = Modifier) {
  val rows = remember(text) { TvQr.matrix(text) }
  Canvas(modifier.size(size).semantics { contentDescription = description }) {
    drawRoundRect(Color.White, cornerRadius = CornerRadius(8.dp.toPx()))
    if (rows.isEmpty()) return@Canvas
    val modules = rows.size + 2 * TvQr.QUIET_ZONE
    // Whole pixels per module keep the edges sharp; the rest is centred.
    val cell = kotlin.math.floor(this.size.minDimension / modules)
    val start = (this.size.minDimension - cell * rows.size) / 2
    for (y in rows.indices) for (x in rows[y].indices) if (rows[y][x]) {
      drawRect(Color.Black, Offset(start + x * cell, start + y * cell), Size(cell, cell))
    }
  }
}
