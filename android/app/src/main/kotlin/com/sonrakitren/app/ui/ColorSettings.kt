package com.sonrakitren.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonrakitren.app.schedule.ColorLimits
import com.sonrakitren.app.schedule.Phase
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlin.math.sign

/** Ekranın kaç dakika kala sarıya ve kırmızıya döneceği. Şerit, seçimin sonucunu hemen gösterir. */
@Composable
fun ColorSettings(limits: ColorLimits, onShift: (yellowBy: Int, redBy: Int) -> Unit, modifier: Modifier = Modifier) {
  Column(modifier.fillMaxWidth()) {
    SettingsTitle("Renkler")
    Row(Modifier.padding(top = 12.dp, bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))) {
      Band(Phase.Relaxed, "${limits.yellowFrom + 1}+ dk", Modifier.weight(1f))
      Band(Phase.Ready, minuteRange(limits.redFrom + 1, limits.yellowFrom), Modifier.weight(1f))
      Band(Phase.Hurry, minuteRange(0, limits.redFrom), Modifier.weight(1f))
    }
    MinuteRow("Sarı", "Sarı sınırını", limits.yellowFrom, 1..ColorLimits.MAX_MINUTES, SignColors.Yellow, { ColorLimits.isValid(it, limits.redFrom) }) { onShift(it, 0) }
    MinuteRow("Kırmızı", "Kırmızı sınırını", limits.redFrom, 1..ColorLimits.MAX_MINUTES, SignColors.Red, { ColorLimits.isValid(limits.yellowFrom, it) }) { onShift(0, it) }
  }
}

internal fun minuteRange(from: Int, to: Int) = if (from == to) "$from dk" else "$from-$to dk"

@Composable
private fun Band(phase: Phase, text: String, modifier: Modifier) {
  val colors = phase.colors()
  Box(modifier.background(colors.field).heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
    Text(text, style = SignText, color = colors.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
  }
}

/**
 * Dakika ayarı: adı ve değeri üstte, altında − ve + arasında hat çizgisi gibi bir sürgü. Sürgü hızlı, düğmeler tek tek
 * ayarlar. [spoken]: "… azalt" diye okunacak ad.
 */
@Composable
internal fun MinuteRow(
  label: String,
  spoken: String,
  minutes: Int,
  range: IntRange,
  color: Color = SignColors.Navy,
  isAllowed: (Int) -> Boolean = { it in range },
  text: String = "$minutes dk kala",
  note: String? = null,
  onShift: (Int) -> Unit,
) {
  Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(label, Modifier.weight(1f).alignByBaseline(), style = SignText, color = SignColors.Navy, fontSize = 20.sp)
      Text(
        text,
        Modifier.alignByBaseline().semantics { liveRegion = LiveRegionMode.Polite },
        style = SignText,
        color = SignColors.Navy,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
      )
    }
    if (note != null) Text(note, style = SignText, color = SignColors.Navy, fontSize = 16.sp)
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
      RoundButton("−", "$spoken azalt", isAllowed(minutes - 1)) { onShift(-1) }
      RailSlider(minutes, range, color, isAllowed, onShift, Modifier.weight(1f))
      RoundButton("+", "$spoken artır", isAllowed(minutes + 1)) { onShift(1) }
    }
  }
}

/**
 * Yalnızca halkasından tutulunca kayar. Çizginin başka yerine dokunmak ya da oradan sayfayı yana kaydırmak ayarı
 * değiştirmez; yoksa tren ekranına geçmek isteyen, fark etmeden ayarını bozardı.
 */
@Composable
private fun RailSlider(value: Int, range: IntRange, color: Color, isAllowed: (Int) -> Boolean, onShift: (Int) -> Unit, modifier: Modifier) {
  val latestValue by rememberUpdatedState(value)
  val latestAllowed by rememberUpdatedState(isAllowed)
  val latestOnShift by rememberUpdatedState(onShift)
  val haptics = LocalHapticFeedback.current
  val position = animateFloatAsState((value - range.first).toFloat() / (range.last - range.first), spring(stiffness = Spring.StiffnessMedium), label = "slider")
  Canvas(
    // Ekran okuyucu için yanındaki düğmeler var.
    modifier.height(48.dp).clearAndSetSemantics {}.pointerInput(range) {
      val end = SliderEnd.toPx()
      val step = (size.width - 2 * end) / (range.last - range.first)
      fun xOf(minutes: Int) = end + step * (minutes - range.first)
      awaitEachGesture {
        val down = awaitFirstDown()
        // Hızlı çekişte ekran yenilenmeden birkaç hareket gelir; değer burada izlenmezse aynı fark tekrar eklenir.
        var current = latestValue
        val grip = down.position.x - xOf(current)
        if (grip.absoluteValue > 28.dp.toPx()) return@awaitEachGesture
        fun slideTo(x: Float) {
          val target = (range.first + (x - grip - end) / step).roundToInt().coerceIn(range)
          val direction = (target - current).sign
          var reached = current
          while (reached != target && latestAllowed(reached + direction)) reached += direction
          if (reached != current) {
            latestOnShift(reached - current)
            current = reached
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
          }
        }
        val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
        slideTo(drag.position.x)
        horizontalDrag(drag.id) { change ->
          change.consume()
          slideTo(change.position.x)
        }
      }
    }
  ) {
    val end = SliderEnd.toPx()
    val y = size.height / 2
    val x = end + (size.width - 2 * end) * position.value
    val thickness = 12.dp.toPx()
    drawLine(SignColors.Mist, Offset(thickness / 2, y), Offset(size.width - thickness / 2, y), thickness, StrokeCap.Round)
    drawLine(color, Offset(thickness / 2, y), Offset(x, y), thickness, StrokeCap.Round)
    drawCircle(SignColors.White, 12.dp.toPx(), Offset(x, y))
    drawCircle(SignColors.Navy, 11.dp.toPx(), Offset(x, y), style = Stroke(7.dp.toPx()))
  }
}

private val SliderEnd = 15.dp

@Composable
internal fun RoundButton(sign: String, description: String, enabled: Boolean, onClick: () -> Unit) {
  FilledTonalIconButton(onClick, Modifier.size(48.dp).semantics { contentDescription = description }, enabled = enabled) {
    Text(sign, Modifier.clearAndSetSemantics {}, fontSize = 24.sp, fontWeight = FontWeight.Bold)
  }
}
