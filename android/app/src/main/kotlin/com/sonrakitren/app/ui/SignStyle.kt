package com.sonrakitren.app.ui

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.sonrakitren.app.R
import com.sonrakitren.app.schedule.Board
import com.sonrakitren.app.schedule.Phase

object SignColors {
  val Navy = Color(0xFF1C2547)
  val White = Color.White
  /** Beyaz ekranlarda düğme ve alan zemini. */
  val Mist = Color(0xFFE9EDF4)
  val Green = Color(0xFF1B7A4B)
  val Yellow = Color(0xFFF7C325)
  val Red = Color(0xFFB13324)
}

/** Ekranın rengi, üstündeki yazının rengi ve trenin henüz geçmediği hattın rengi. */
data class FieldColors(val field: Color, val ink: Color, val rail: Color)

fun Phase.colors(): FieldColors =
  when (this) {
    Phase.Relaxed -> FieldColors(SignColors.Green, SignColors.White, Color(0xFF115C37))
    // Sarı üstünde beyaz yazı güneşte okunmaz.
    Phase.Ready -> FieldColors(SignColors.Yellow, SignColors.Navy, Color(0xFFD9A000))
    Phase.Hurry -> FieldColors(SignColors.Red, SignColors.White, Color(0xFF8A2317))
  }

/**
 * Durak adlarının renkleri. Hep lacivert tabelanın üstünde durur; hiçbir renk tek başına hem kırmızıda hem sarıda hem
 * yeşilde okunmaz.
 */
val StationPalette =
  listOf(
    Color(0xFF7CCBFF),
    Color(0xFFFF9CCB),
    Color(0xFFFFA95C),
    Color(0xFFC9ABFF),
    Color(0xFF5FE6D4),
    Color(0xFFC6F06A),
    Color(0xFFFFA093),
    Color(0xFFE2BE8C),
  )

val ClosedColors = FieldColors(SignColors.Navy, SignColors.White, Color(0xFF3E4A7C))

fun Board.colors(): FieldColors =
  when (this) {
    is Board.Countdown -> phase.colors()
    is Board.Closed -> ClosedColors
  }

/** Bricolage Grotesque tek dosyada bütün kalınlık ve genişlikleri taşır. */
@OptIn(ExperimentalTextApi::class)
private fun bricolage(name: FontWeight, weight: Int, width: Float, opticalSize: Float) =
  Font(
    R.font.bricolage,
    name,
    variationSettings =
      FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width), FontVariation.Setting("opsz", opticalSize)),
  )

private val SignFamily = FontFamily(bricolage(FontWeight.Normal, 480, 100f, 20f), bricolage(FontWeight.Bold, 720, 100f, 28f))

/** Dar kesim, dakikayı ekrana sığan en büyük boyda göstermeyi sağlar. */
private val NumberFamily = FontFamily(bricolage(FontWeight.Bold, 780, 78f, 96f))

/** Rakamlar eşit genişlikte: sayı değişirken yazı sağa sola oynamaz. */
val SignText = TextStyle(fontFamily = SignFamily, fontFeatureSettings = "tnum")

/** Dev dakika: "11" dağılmasın diye rakamlar orantılı, üst ve alt boşluk kırpılmış. */
val BigNumber =
  SignText.copy(
    fontFamily = NumberFamily,
    fontWeight = FontWeight.Bold,
    fontFeatureSettings = "pnum",
    letterSpacing = (-0.015).em,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
  )

private val SignScheme =
  lightColorScheme(
    primary = SignColors.Navy,
    onPrimary = SignColors.White,
    primaryContainer = SignColors.Mist,
    onPrimaryContainer = SignColors.Navy,
    secondaryContainer = SignColors.Mist,
    onSecondaryContainer = SignColors.Navy,
    surfaceContainerHighest = SignColors.Mist,
    surface = SignColors.White,
    onSurface = SignColors.Navy,
    surfaceContainerHigh = SignColors.White,
    onSurfaceVariant = Color(0xFF4A5375),
    outline = Color(0xFF7A839E),
    outlineVariant = Color(0xFFCDD3E0),
    error = SignColors.Red,
  )

/** Hazır bileşenler (düğme, iletişim kutusu, metin alanı) da tabela renklerini ve yazısını kullansın. */
@Composable
fun SignTheme(content: @Composable () -> Unit) {
  val base = Typography()
  val stretch = LocalOverscrollFactory.current
  val releasing = remember(stretch) { stretch?.let(::ReleasingStretchFactory) }
  MaterialTheme(
    colorScheme = SignScheme,
    typography =
      base.copy(
        headlineSmall = base.headlineSmall.merge(SignText).copy(fontWeight = FontWeight.Bold),
        bodyLarge = base.bodyLarge.merge(SignText).copy(fontSize = 19.sp),
        bodyMedium = base.bodyMedium.merge(SignText).copy(fontSize = 17.sp, lineHeight = 24.sp),
        bodySmall = base.bodySmall.merge(SignText).copy(fontSize = 16.sp),
        labelLarge = base.labelLarge.merge(SignText).copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
      ),
  ) {
    CompositionLocalProvider(LocalOverscrollFactory provides releasing, content = content)
  }
}
