package com.sonrakitren.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Soldaki hat: bütün ekranlarda aynı yerde durur, yazılar onun sağından başlar. */
internal val RailX = 44.dp
internal val ContentStart = 88.dp
internal val ContentEnd = 20.dp
private val RailWidth = 20.dp
private val RingRadius = 19.dp
private val TrainSize = 42.dp to 86.dp

/** Hattın nereden başlayacağını ve trenin nereden yola çıkacağını, yazıların yerleştiği yerden öğrenir. */
internal class RailMarks {
  private var container: LayoutCoordinates? = null

  /** Durak halkasının ve ilk trenin satırının ortası; yerleşmediyse NaN. */
  var ring by mutableFloatStateOf(Float.NaN)
    private set

  var start by mutableFloatStateOf(Float.NaN)
    private set

  val containerMark = Modifier.onPlaced { container = it }
  val ringMark = Modifier.onPlaced { coordinates -> middleOf(coordinates)?.let { ring = it } }
  val startMark = Modifier.onPlaced { coordinates -> middleOf(coordinates)?.let { start = it } }

  private fun middleOf(coordinates: LayoutCoordinates): Float? =
    container?.takeIf { it.isAttached }?.localPositionOf(coordinates, Offset(0f, coordinates.size.height / 2f))?.y
}

/** Durak halkasından ekranın altına inen hat. */
internal fun DrawScope.drawRail(ringY: Float, line: Color, ring: Color, hole: Color, travelled: (DrawScope.(x: Float) -> Unit)? = null) {
  if (ringY.isNaN()) return
  val x = RailX.toPx()
  drawLine(line, Offset(x, ringY), Offset(x, size.height), RailWidth.toPx())
  travelled?.invoke(this, x)
  val stroke = 10.dp.toPx()
  drawCircle(hole, RingRadius.toPx() - stroke / 2, Offset(x, ringY))
  drawCircle(ring, RingRadius.toPx() - stroke / 2, Offset(x, ringY), style = Stroke(stroke))
}

/**
 * Yukarıdan görünen tren ve önünde kalan yol. [position] 0'da kendi satırında, 1'de durakta; 1'i geçerken duraktan
 * çıkıp silinir, 0'ın altındayken belirir.
 */
internal fun DrawScope.drawTrain(x: Float, ringY: Float, startY: Float, position: Float, ink: Color, field: Color) {
  val train = Size(TrainSize.first.toPx(), TrainSize.second.toPx())
  val arrived = ringY + RingRadius.toPx() + 6.dp.toPx()
  val departed = (startY - train.height / 2).coerceAtLeast(arrived)
  val top = departed + (arrived - departed) * position
  val alpha = (1f - maxOf(position - 1f, -position) / 0.25f).coerceIn(0f, 1f)
  if (top > ringY) drawLine(ink, Offset(x, ringY), Offset(x, top.coerceAtMost(size.height)), RailWidth.toPx())
  if (alpha == 0f) return

  val left = x - train.width / 2
  val edge = 5.dp.toPx()
  val corner = 19.dp.toPx()
  drawRoundRect(
    field,
    Offset(left - edge, top - edge),
    Size(train.width + 2 * edge, train.height + 2 * edge),
    CornerRadius(corner + edge),
    alpha = alpha,
  )
  drawRoundRect(ink, Offset(left, top), train, CornerRadius(corner), alpha = alpha)
  // Ön cam ve tavan çizgileri.
  val glass = Size(26.dp.toPx(), 12.dp.toPx())
  drawRoundRect(field, Offset(x - glass.width / 2, top + 10.dp.toPx()), glass, CornerRadius(6.dp.toPx()), alpha = alpha)
  repeat(3) { i ->
    val y = top + (37 + 14 * i).dp.toPx()
    drawRoundRect(field, Offset(x - 11.dp.toPx(), y), Size(22.dp.toPx(), 4.dp.toPx()), CornerRadius(2.dp.toPx()), alpha = alpha * 0.55f)
  }
}

/** Satırın hattaki durağı. Satır [ContentStart]'tan başlar; durak onun solunda, hattın üstünde durur. */
internal fun Modifier.railStop(outer: Color, inner: Color? = null) = drawBehind {
  val center = Offset((RailX - ContentStart).toPx(), size.height / 2)
  drawCircle(outer, (if (inner == null) 6.dp else 10.dp).toPx(), center)
  if (inner != null) drawCircle(inner, 7.dp.toPx(), center)
}

/** Ekranın başlığı: üstte küçük durak adı, altında büyük yön. Halka büyük yazının hizasındadır. */
@Composable
internal fun StationTitle(small: String, large: String, ink: Color, marks: RailMarks, modifier: Modifier = Modifier) {
  Column(modifier) {
    Text(small, style = SignText, color = ink, fontSize = 20.sp, lineHeight = 24.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    DirectionText(large, ink, marks.ringMark)
  }
}

/** Ekranın en büyük başlığı; uzunsa küçülerek tek satıra sığar. */
@Composable
internal fun DirectionText(text: String, ink: Color, modifier: Modifier = Modifier) =
  Text(
    text,
    modifier,
    style = SignText,
    color = ink,
    autoSize = TextAutoSize.StepBased(minFontSize = 22.sp, maxFontSize = 44.sp, stepSize = 2.sp),
    lineHeight = 1.15.em,
    letterSpacing = (-0.03).em,
    fontWeight = FontWeight.Bold,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
  )
