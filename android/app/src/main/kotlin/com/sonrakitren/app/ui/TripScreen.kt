package com.sonrakitren.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.sonrakitren.app.scan.Certainty
import com.sonrakitren.app.scan.SolvedTime
import com.sonrakitren.app.schedule.Days
import com.sonrakitren.app.schedule.Timetable
import com.sonrakitren.app.schedule.Trip
import com.sonrakitren.app.schedule.formatTime
import com.sonrakitren.app.schedule.latestBy
import com.sonrakitren.app.schedule.stationsFrom
import com.sonrakitren.app.schedule.trips

private enum class TripField { From, To, Time }

/** "Şu saatte orada olmalıyım": en geç hangi trene binileceğini söyler. */
@Composable
fun TripScreen(
  timetable: Timetable,
  /** İlk açılışta seçili gelen duraklar. */
  startFrom: String?,
  startTo: String?,
  /** Bugün hafta sonu mu; iki tarife de yüklüyse değiştirilebilir. */
  isWeekend: Boolean,
  onLeave: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onLeave)
  var from by rememberSaveable { mutableStateOf(startFrom) }
  var to by rememberSaveable { mutableStateOf(startTo) }
  var deadline by rememberSaveable { mutableIntStateOf(9 * 60) }
  var wantsWeekend by rememberSaveable { mutableStateOf(isWeekend) }
  var editing by remember { mutableStateOf<TripField?>(null) }

  val loaded = timetable.days
  val days = if (loaded == Days.All) (if (wantsWeekend) Days.Weekend else Days.Weekday) else loaded ?: Days.Weekday
  val reachable = remember(timetable, from) { from?.let(timetable::stationsFrom).orEmpty() }
  val target = to?.takeIf { it in reachable }
  val trips = remember(timetable, from, target, days) { from?.let { start -> target?.let { timetable.trips(start, it, days) } } }

  // Surface, alttaki ekranların dokunuşları almasını engeller.
  Surface(modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
      Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 24.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Yetişmem gerek", Modifier.weight(1f), style = SignText, color = SignColors.Navy, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.02).em, fontWeight = FontWeight.Bold)
        SmallButton("Kapat", onLeave)
      }
      Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Choice("Bineceğin durak", from ?: "Seç") { editing = TripField.From }
        Choice("İneceğin durak", target ?: "Seç") { editing = if (from == null) TripField.From else TripField.To }
        Choice("Orada olacağın saat", formatTime(deadline)) { editing = TripField.Time }
        if (loaded == Days.All) {
          SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(false to "Hafta içi", true to "Hafta sonu").forEachIndexed { index, (weekend, label) ->
              SegmentedButton(selected = wantsWeekend == weekend, onClick = { wantsWeekend = weekend }, shape = SegmentedButtonDefaults.itemShape(index, 2), icon = {}) { Text(label, maxLines = 1) }
            }
          }
        } else {
          Explanation(if (days == Days.Weekend) "Hafta sonu tarifesine göre." else "Hafta içi tarifesine göre.")
        }
        if (trips != null) Answer(trips, deadline)
      }
      Explanation("Saatler tarifeye göredir, gecikmeler bilinmez.", Modifier.padding(24.dp).windowInsetsPadding(WindowInsets.navigationBars))
    }
  }

  when (editing) {
    TripField.From -> StationDialog("Bineceğin durak", timetable.stations, from, onPick = { from = it; editing = null }, onDismiss = { editing = null })
    TripField.To -> StationDialog("İneceğin durak", reachable, target, onPick = { to = it; editing = null }, onDismiss = { editing = null })
    TripField.Time ->
      TimeDialog(
        time = SolvedTime(deadline, Certainty.Read),
        onDone = { minute ->
          deadline = minute
          editing = null
        },
        onDelete = null,
        onDismiss = { editing = null },
        title = "Kaçta orada olmalısın?",
        label = "Varış saati",
        action = "Tamam",
      )
    null -> {}
  }
}

@Composable
private fun Answer(trips: List<Trip>, deadline: Int) {
  val latest = trips.latestBy(deadline)
  val best = latest.firstOrNull()
  if (best == null) {
    val first = trips.firstOrNull()
    CheckNote(if (first == null) "Bu günler için tren bulunamadı." else "Bu saate yetişen tren yok. İlk tren ${formatTime(first.departure)}, varışı ${formatTime(first.arrival)}.")
    return
  }
  Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SignColors.Navy).padding(18.dp)) {
    Text("En geç bu trene bin", style = SignText, color = SignColors.White, fontSize = 18.sp)
    Text(formatTime(best.departure), style = BigNumber, color = SignColors.White, fontSize = 72.sp, lineHeight = 80.sp, maxLines = 1)
    Text("varış ${formatTime(best.arrival)}, yol ${best.arrival - best.departure} dk", style = SignText, color = SignColors.White, fontSize = 19.sp)
  }
  if (latest.size > 1) {
    Explanation("Daha rahat gitmek istersen")
    latest.drop(1).forEach { trip ->
      Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(formatTime(trip.departure), Modifier.weight(1f), style = SignText, color = SignColors.Navy, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("varış ${formatTime(trip.arrival)}", style = SignText, color = SignColors.Navy, fontSize = 18.sp)
      }
    }
  }
}

/** Dokununca değiştirilen değer. */
@Composable
private fun Choice(label: String, value: String, onClick: () -> Unit) {
  Column(
    Modifier.fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(SignColors.Mist)
      .clickable(onClickLabel = "Değiştir", role = Role.Button, onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 10.dp)
  ) {
    Text(label, style = SignText, color = SignColors.Navy, fontSize = 16.sp)
    Text(value, style = SignText, color = SignColors.Navy, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
  }
}

/** Durak listesi. [onClear] verilmişse seçim kaldırılabilir. */
@Composable
internal fun StationDialog(title: String, stations: List<String>, selected: String?, onPick: (String) -> Unit, onDismiss: () -> Unit, onClear: (() -> Unit)? = null) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      LazyColumn(Modifier.heightIn(max = 420.dp)) {
        items(stations) { station ->
          Text(
            station,
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(if (station == selected) SignColors.Mist else SignColors.White)
              .clickable(role = Role.Button) { onPick(station) }
              .padding(horizontal = 12.dp, vertical = 12.dp),
            style = SignText,
            color = SignColors.Navy,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    },
    confirmButton = { TextButton(onDismiss) { Text("Vazgeç") } },
    dismissButton = { if (onClear != null && selected != null) TextButton(onClear) { Text("Seçimi kaldır") } },
  )
}
