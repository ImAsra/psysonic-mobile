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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

/**
 * A QR code as rows of dark (true) and light modules, without the quiet zone. Level H (30 %
 * correction) so the Psysonic P can cover its middle (Frank, 05.12.2026).
 */
object TvQr {
  fun matrix(text: String): List<BooleanArray> {
    val code = Encoder.encode(text, ErrorCorrectionLevel.H, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"))
    val m = code.matrix
    return List(m.height) { y -> BooleanArray(m.width) { x -> m.get(x, y).toInt() == 1 } }
  }

  /** The modules under the P in the middle, its ground included (one range for rows and columns). */
  fun logoBox(size: Int): IntRange {
    var side = kotlin.math.round(size * 0.36).toInt()
    if ((size - side) % 2 != 0) side += 1
    val start = (size - side) / 2
    return start until start + side
  }

  /** Light modules around the code, as the QR standard asks, so phone cameras find it. */
  const val QUIET_ZONE = 4
}

/** A QR code, dark on white whatever the theme (phone cameras need the contrast). */
@Composable
fun TvQrCode(text: String, size: Dp, description: String, modifier: Modifier = Modifier) {
  val rows = remember(text) { TvQr.matrix(text) }
  val mark = rememberVectorPainter(TvMark)
  Canvas(modifier.size(size).semantics { contentDescription = description }) {
    drawRoundRect(Color.White, cornerRadius = CornerRadius(8.dp.toPx()))
    if (rows.isEmpty()) return@Canvas
    val modules = rows.size + 2 * TvQr.QUIET_ZONE
    // Whole pixels per module keep the edges sharp; the rest is centred.
    val cell = kotlin.math.floor(this.size.minDimension / modules)
    val start = (this.size.minDimension - cell * rows.size) / 2
    val box = TvQr.logoBox(rows.size)
    for (y in rows.indices) for (x in rows[y].indices) if (rows[y][x] && !(y in box && x in box)) {
      drawRect(Color.Black, Offset(start + x * cell, start + y * cell), Size(cell, cell))
    }
    // The P from the app's own mark, on the white ground with a module of margin.
    val boxSide = cell * box.count()
    val inner = boxSide - 2 * cell
    val markSize = mark.intrinsicSize
    val scale = minOf(inner / markSize.width, inner / markSize.height)
    val w = markSize.width * scale
    val h = markSize.height * scale
    translate(start + box.first * cell + (boxSide - w) / 2, start + box.first * cell + (boxSide - h) / 2) {
      // One dark mauve on the white ground: the mark's light gradient was faint there (seen on the projector).
      with(mark) { draw(Size(w, h), colorFilter = ColorFilter.tint(TvColors.MauveDeep)) }
    }
  }
}
