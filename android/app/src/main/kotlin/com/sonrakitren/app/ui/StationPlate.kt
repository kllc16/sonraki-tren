package com.sonrakitren.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.sonrakitren.app.schedule.Route
import com.sonrakitren.app.schedule.stationKey
import com.sonrakitren.app.schedule.stationParts

/** [colors]: durakların [StationPalette] içindeki sıraları. */
internal fun stationColor(route: Route, colors: Map<String, Int>): Color = StationPalette[(colors[route.stationKey] ?: 0) % StationPalette.size]

/** Durak tabelası: adı durağın kendi renginde, "durağı" beyaz. Tren ekranında büyük, listede [small]. */
@Composable
internal fun StationPlate(station: String, color: Color, modifier: Modifier = Modifier, plate: Color = SignColors.Navy, small: Boolean = false) {
  val (name, word) = stationParts(station)
  Text(
    buildAnnotatedString {
      withStyle(SpanStyle(color = color)) { append(name) }
      append(word)
    },
    modifier
      .background(plate, RoundedCornerShape(if (small) 8.dp else 12.dp))
      .padding(horizontal = if (small) 9.dp else 14.dp, vertical = if (small) 3.dp else 5.dp),
    style = SignText,
    color = SignColors.White,
    autoSize = TextAutoSize.StepBased(minFontSize = if (small) 11.sp else 16.sp, maxFontSize = if (small) 17.sp else 32.sp, stepSize = 1.sp),
    lineHeight = 1.2.em,
    letterSpacing = (-0.01).em,
    fontWeight = FontWeight.Bold,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
  )
}
