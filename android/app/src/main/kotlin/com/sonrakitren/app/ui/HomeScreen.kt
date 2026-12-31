package com.sonrakitren.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonrakitren.app.R
import com.sonrakitren.app.ScanState
import com.sonrakitren.app.reminder.LeadRange
import com.sonrakitren.app.scan.ScanProblem
import com.sonrakitren.app.schedule.Board
import com.sonrakitren.app.schedule.ColorLimits
import com.sonrakitren.app.schedule.Days
import com.sonrakitren.app.schedule.Route
import com.sonrakitren.app.schedule.WalkRange
import com.sonrakitren.app.schedule.forWalk
import com.sonrakitren.app.schedule.formatTime
import com.sonrakitren.app.schedule.stationKey

/** Tabela fotoğrafının eklendiği ana ekran. */
@Composable
fun HomeScreen(
  scroll: ScrollState,
  routes: List<Route>,
  boardOf: (Route) -> Board,
  scan: ScanState,
  onTakePhoto: () -> Unit,
  onPickPhoto: () -> Unit,
  onPickPdfs: () -> Unit,
  loadedDays: Days?,
  onChooseStation: () -> Unit,
  onPlanTrip: () -> Unit,
  onShowTour: () -> Unit,
  onTryAi: () -> Unit,
  onCancelReading: () -> Unit,
  onBackToPrevious: () -> Unit,
  hasAiKey: Boolean,
  onForgetAiKey: () -> Unit,
  onOpenRoute: (Route) -> Unit,
  onEditRoute: (Route) -> Unit,
  onMoveRoute: (Route, Int) -> Unit,
  limits: ColorLimits,
  onShiftLimits: (yellowBy: Int, redBy: Int) -> Unit,
  walks: Map<String, Int>,
  stationColors: Map<String, Int>,
  onShiftWalk: (station: String, by: Int) -> Unit,
  reminderLead: Int,
  onShiftReminderLead: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val marks = remember { RailMarks() }
  Box(modifier.fillMaxSize().background(SignColors.White)) {
    // Yazılar saat ve pil simgelerinin altına girmez; hat ise ekranın dibine kadar iner.
    Column(
      Modifier.fillMaxSize()
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
        .verticalScroll(scroll)
        .then(marks.containerMark)
        .drawBehind { drawRail(marks.ring, SignColors.Navy, SignColors.Navy, SignColors.White) }
        .padding(top = 32.dp, start = ContentStart, end = ContentEnd)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(bottom = PageStopsHeight + 24.dp)
    ) {
      StationTitle("Sonraki Tren", "Tabela ekle", SignColors.Navy, marks)
      Spacer(Modifier.height(20.dp))
      if (scan is ScanState.Reading) {
        Column(
          Modifier.fillMaxWidth().heightIn(min = 156.dp),
          verticalArrangement = Arrangement.Center,
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          CircularProgressIndicator()
          Text(
            if (scan.byAi) "Yapay zekâ okuyor, bir dakika sürebilir" else "Saatler okunuyor",
            Modifier.padding(top = 16.dp),
            style = SignText,
            color = SignColors.Navy,
            fontSize = 21.sp,
            textAlign = TextAlign.Center,
          )
          if (scan.byAi) TextButton(onCancelReading) { Text("Vazgeç") }
        }
      } else {
        val failed = scan as? ScanState.Failed
        Text(
          failed?.problem?.advice() ?: "Tren saatleri tabelasının fotoğrafını ya da TCDD'nin tarife PDF'lerini ekle, her yön için bir ekran hazırlansın.",
          style = SignText,
          color = if (failed != null) SignColors.Red else SignColors.Navy,
          fontSize = 18.sp,
          lineHeight = 25.sp,
        )
        Spacer(Modifier.height(20.dp))
        if (failed != null && failed.problem != ScanProblem.Unreadable && failed.problem != ScanProblem.BadPdf) {
          val label =
            when (failed.problem) {
              ScanProblem.NoTimes -> "Yapay zekâ ile dene"
              ScanProblem.BadKey -> "Anahtarı yeniden gir"
              else -> "Yapay zekâ ile yeniden dene"
            }
          BigButton(label, null, main = false, onTryAi)
          if (failed.previous != null) {
            TextButton(onBackToPrevious, Modifier.fillMaxWidth()) { Text("Telefonun okuduğuna dön") }
          }
          Spacer(Modifier.height(10.dp))
        }
        BigButton("Fotoğraf çek", R.drawable.ic_camera, main = true, onTakePhoto)
        Spacer(Modifier.height(10.dp))
        BigButton("Galeriden seç", R.drawable.ic_gallery, main = false, onPickPhoto)
        Spacer(Modifier.height(10.dp))
        BigButton(pdfButtonLabel(loadedDays), R.drawable.ic_pdf, main = false, onPickPdfs)
        if (loadedDays != null) {
          Explanation(loadedPdfs(loadedDays), Modifier.padding(horizontal = 4.dp, vertical = 10.dp))
          BigButton("Tarifeden durak seç", R.drawable.ic_pdf, main = false, onChooseStation)
          Spacer(Modifier.height(10.dp))
          BigButton("Yetişmem gerek", R.drawable.ic_clock, main = false, onPlanTrip)
        }
        Spacer(Modifier.height(10.dp))
        BigButton("Nasıl kullanılır?", R.drawable.ic_help, main = false, onShowTour)
      }

      if (routes.isNotEmpty()) SavedRoutes(routes, boardOf, { stationColor(it, stationColors) }, onOpenRoute, onEditRoute, onMoveRoute, Modifier.padding(top = 40.dp))

      ColorSettings(limits, onShiftLimits, Modifier.padding(top = 40.dp))

      if (routes.isNotEmpty()) {
        Column(Modifier.padding(top = 40.dp)) {
          SettingsTitle(
            "Yürüme süresi",
            "Durağa kaç dakikada yürüdüğünü ayarlarsan renkler buna uyar: sarıda çıkma vakti, kırmızıda yürüyerek yetişemezsin.",
          )
          routes.distinctBy { it.stationKey }.forEach { route ->
            key(route.stationKey) {
              val minutes = walks[route.stationKey] ?: 0
              val colors = limits.forWalk(minutes)
              MinuteRow(
                route.station,
                "${route.station}, yürüme süresini",
                minutes,
                WalkRange,
                text = if (minutes == 0) "Ayarlanmadı" else "$minutes dk",
                note = if (minutes == 0) null else "Sarı ${minuteRange(colors.redFrom + 1, colors.yellowFrom)}",
              ) { onShiftWalk(route.stationKey, it) }
            }
          }
        }
      }

      Column(Modifier.padding(top = 40.dp)) {
        SettingsTitle("Haber verme", "Tren ekranında zilli bir saate dokunursan, o tren kalkmadan önce bildirim gelir.")
        MinuteRow("Bildirim", "Bildirim süresini", reminderLead, LeadRange, onShift = onShiftReminderLead)
      }

      if (hasAiKey) {
        Column(Modifier.padding(top = 40.dp)) {
          SettingsTitle(
            "Yapay zekâ",
            "Gemini anahtarın bu telefonda kayıtlı. Yalnızca \"Yapay zekâ ile dene\"ye bastığında fotoğraf Google'a gönderilir.",
          )
          SmallButton("Anahtarı sil", onForgetAiKey, Modifier.padding(top = 8.dp), SignColors.Red)
        }
      }
    }
    // Sayfa göstergesinin altından geçen yazılar onu okunmaz yapmasın.
    Box(
      Modifier.align(Alignment.BottomEnd).fillMaxWidth().padding(start = RailX + 24.dp).windowInsetsPadding(WindowInsets.navigationBars).height(PageStopsHeight + 16.dp)
        .background(Brush.verticalGradient(0f to SignColors.White.copy(alpha = 0f), 0.35f to SignColors.White))
    )
    Box(Modifier.align(Alignment.BottomEnd).fillMaxWidth().padding(start = RailX + 24.dp).windowInsetsBottomHeight(WindowInsets.navigationBars).background(SignColors.White))
  }
}

/** Ekranın ana işlerini başlatan geniş düğme. */
@Composable
private fun BigButton(label: String, @DrawableRes icon: Int?, main: Boolean, onClick: () -> Unit) {
  Button(
    onClick,
    Modifier.fillMaxWidth().heightIn(min = if (main) 72.dp else 60.dp),
    shape = RoundedCornerShape(18.dp),
    colors = if (main) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
  ) {
    if (icon != null) Icon(painterResource(icon), contentDescription = null, Modifier.padding(end = 14.dp).size(28.dp))
    Text(label, if (icon != null) Modifier.weight(1f) else Modifier, fontSize = if (main) 22.sp else 19.sp)
  }
}

/** Satırların yanındaki küçük düğme. */
@Composable
internal fun SmallButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = SignColors.Navy) {
  FilledTonalButton(
    onClick,
    modifier.heightIn(min = 40.dp),
    colors = ButtonDefaults.filledTonalButtonColors(contentColor = color),
    contentPadding = PaddingValues(horizontal = 14.dp),
  ) {
    Text(label, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 17.sp))
  }
}

private fun ScanProblem.advice(): String =
  when (this) {
    ScanProblem.NoTimes -> "Bu fotoğrafta saat bulunamadı. Tabelayı daha yakından ve düz çekip tekrar dene."
    ScanProblem.Unreadable -> "Fotoğraf açılamadı. Başka bir fotoğraf dene."
    ScanProblem.BadPdf -> "Bu PDF'teki tablo tanınmadı. TCDD Taşımacılık'ın Başkentray hafta içi ya da hafta sonu tarifesini seç. Kayıtlı saatlerin değişmedi."
    ScanProblem.BadKey -> "Google bu Gemini anahtarını kabul etmedi. Anahtarı kontrol edip yeniden gir."
    ScanProblem.Quota -> "Gemini'nin ücretsiz kullanım sınırı doldu. Biraz sonra ya da yarın yeniden dene."
    ScanProblem.Busy -> "Gemini şu anda yanıt vermiyor. Birkaç dakika sonra yeniden dene."
    ScanProblem.Offline -> "İnternete bağlanılamadı. Bağlantını kontrol edip yeniden dene."
    ScanProblem.AiFailed -> "Yapay zekâ bu fotoğrafı okuyamadı. Yeniden dene ya da tabelayı daha yakından çek."
  }

/** Her ayar başlığı hatta bir duraktır. */
@Composable
internal fun SettingsTitle(title: String, explanation: String? = null) {
  Text(title, Modifier.fillMaxWidth().railStop(SignColors.White), style = SignText, color = SignColors.Navy, fontSize = 26.sp, fontWeight = FontWeight.Bold)
  if (explanation != null) {
    Text(explanation, Modifier.padding(top = 4.dp), style = SignText, color = SignColors.Navy, fontSize = 17.sp, lineHeight = 23.sp)
  }
}

/** Listedeki sıra, yana kaydırınca gelen ekranların da sırasıdır. */
@Composable
private fun SavedRoutes(
  routes: List<Route>,
  boardOf: (Route) -> Board,
  colorOf: (Route) -> Color,
  onOpen: (Route) -> Unit,
  onEdit: (Route) -> Unit,
  onMove: (Route, Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  var wantsSorting by remember { mutableStateOf(false) }
  val sorting = wantsSorting && routes.size > 1
  Column(modifier) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).railStop(SignColors.White), verticalAlignment = Alignment.CenterVertically) {
      Text(
        "Kayıtlı yönler",
        Modifier.weight(1f),
        style = SignText,
        color = SignColors.Navy,
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
      )
      if (routes.size > 1) SmallButton(if (sorting) "Tamam" else "Sırala", { wantsSorting = !sorting })
    }
    routes.forEachIndexed { index, route ->
      key(route.id) {
        val board = boardOf(route)
        val colors = board.colors()
        Row(
          Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 64.dp).railStop(SignColors.White, colors.field),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          RouteSummary(
            route,
            colorOf(route),
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(enabled = !sorting, onClickLabel = "Ekranı aç") { onOpen(route) },
          )
          Spacer(Modifier.width(8.dp))
          if (sorting) {
            val name = "${route.station}, ${route.direction} yönü"
            RoundButton("↑", "$name, yukarı taşı", enabled = index > 0) { onMove(route, -1) }
            Spacer(Modifier.width(8.dp))
            RoundButton("↓", "$name, aşağı taşı", enabled = index < routes.lastIndex) { onMove(route, 1) }
          } else {
            Column(horizontalAlignment = Alignment.End) {
              Text(board.short(), Modifier.padding(end = 4.dp), style = SignText, color = SignColors.Navy, fontSize = 23.sp, fontWeight = FontWeight.Bold)
              SmallButton("Düzenle", { onEdit(route) })
            }
          }
        }
      }
    }
  }
}

/** Kayıtlı yönün yanındaki kısa durum: kalan dakika ya da seferler bittiyse ilk tren. */
private fun Board.short(): String =
  when {
    this is Board.Closed -> next.time
    next.minutesUntil == 0 -> "Şimdi"
    else -> "${next.minutesUntil} dk"
  }

@Composable
private fun RouteSummary(route: Route, stationColor: Color, modifier: Modifier = Modifier) {
  Column(modifier.padding(vertical = 8.dp)) {
    Text("${route.direction} yönü", style = SignText, color = SignColors.Navy, fontSize = 23.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold)
    StationPlate(route.station, stationColor, Modifier.padding(vertical = 4.dp), small = true)
    Text(route.summary(), style = SignText, color = SignColors.Navy, fontSize = 16.sp, lineHeight = 21.sp)
  }
}

private fun Route.summary(): String {
  val weekday = weekday
  val weekend = weekend
  return when {
    weekday == null -> "${weekend?.size} sefer, hafta içi saatleri eklenmedi"
    weekend == null -> "${weekday.size} sefer, hafta sonu saatleri eklenmedi"
    weekday == weekend -> "${weekday.size} sefer, ${formatTime(weekday.first())}-${formatTime(weekday.last())}"
    else -> "hafta içi ${weekday.size}, hafta sonu ${weekend.size} sefer"
  }
}
