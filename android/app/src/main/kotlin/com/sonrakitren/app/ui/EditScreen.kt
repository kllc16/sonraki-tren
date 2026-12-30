package com.sonrakitren.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sonrakitren.app.scan.Certainty
import com.sonrakitren.app.scan.SolvedTime
import com.sonrakitren.app.schedule.KnownDirections
import com.sonrakitren.app.schedule.MINUTES_PER_DAY
import com.sonrakitren.app.schedule.Route
import com.sonrakitren.app.schedule.properName
import com.sonrakitren.app.schedule.routeOf

private fun List<Int>?.toDraft() = TimesDraft(orEmpty().map { SolvedTime(it % MINUTES_PER_DAY, Certainty.Read) })

/** Kayıtlı bir yönün adını, saatlerini ve günlerini değiştirme. */
@Composable
fun EditScreen(
  route: Route,
  otherRoutes: List<Route>,
  onSave: (Route) -> Unit,
  onDelete: () -> Unit,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var station by remember(route) { mutableStateOf(route.station) }
  var direction by remember(route) { mutableStateOf(route.direction) }
  var separateWeekend by remember(route) { mutableStateOf(route.weekday != route.weekend) }
  // Tek tablo varken yalnızca ilki kullanılır; ikincisi anahtar açılınca onun kopyasıyla dolar.
  var weekday by remember(route) { mutableStateOf(route.weekday.toDraft()) }
  var weekend by remember(route) { mutableStateOf((if (separateWeekend) route.weekend else null).toDraft()) }
  var askToDelete by remember { mutableStateOf(false) }

  val weekendMinutes = (if (separateWeekend) weekend else weekday).minutesOfDay
  val changed =
    if (weekday.times.isEmpty() && weekendMinutes.isEmpty()) null
    else
      routeOf(
        if (station == route.station) station else properName(station, otherRoutes.map { it.station }),
        if (direction == route.direction) direction else properName(direction, otherRoutes.map { it.direction }),
        weekday.minutesOfDay,
        weekendMinutes,
      )
  val missing =
    when {
      station.isBlank() -> "Durak adını yaz"
      direction.isBlank() -> "Yön adını yaz"
      changed == null -> "En az bir saat ekle"
      otherRoutes.any { it.id == changed.id } -> "Bu durak ve yön zaten kayıtlı"
      else -> null
    }

  TimesEditor(
    title = "Yönü düzenle",
    missing = missing,
    missingAt = if (changed == null) 1 else 0,
    hasChanges = changed != route,
    leaveWarning = "Yaptığın değişiklikler kaydedilmez.",
    onSave = { changed?.let(onSave) },
    onLeave = onCancel,
    modifier = modifier,
  ) { onEdit ->
    fullRow {
      Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NameField("Durak", station, "Trene bindiğin durak", otherRoutes.map { it.station }) { station = it }
        NameField("Yön", direction, "Trenin gittiği yer", otherRoutes.map { it.direction } + KnownDirections) { direction = it }
        WeekendSwitch(separateWeekend) { separate ->
          if (separate && weekend.times.isEmpty()) weekend = TimesDraft(weekday.times)
          if (!separate && weekday.times.isEmpty()) weekday = TimesDraft(weekend.times)
          separateWeekend = separate
        }
        Explanation(
          if (separateWeekend) "Hafta sonu tabelasının fotoğrafını ana ekrandan da ekleyebilirsin: durak adını aynı yaz, Hafta sonu'nu seç."
          else "Değiştirmek istediğin saate dokun."
        )
      }
    }
    fullRow { TableBand(if (separateWeekend) "Hafta içi" else "Her gün", weekday.times.size, Modifier.padding(bottom = 8.dp)) }
    timeTable(weekday, onEdit)
    if (separateWeekend) {
      fullRow { TableBand("Hafta sonu", weekend.times.size, Modifier.padding(bottom = 8.dp)) }
      timeTable(weekend, onEdit)
    }
    fullRow {
      Box(Modifier.padding(start = 4.dp, bottom = 24.dp)) {
        SmallButton("Bu yönü sil", { askToDelete = true }, color = SignColors.Red)
      }
    }
  }

  if (askToDelete) {
    AlertDialog(
      onDismissRequest = { askToDelete = false },
      title = { Text("${route.direction} yönü silinsin mi?") },
      text = { Text("${route.station} durağından bu yöne giden bütün saatler silinir. Geri almak için tabelayı yeniden eklemen gerekir.") },
      confirmButton = { TextButton(onDelete, colors = ButtonDefaults.textButtonColors(contentColor = SignColors.Red)) { Text("Sil") } },
      dismissButton = { TextButton({ askToDelete = false }) { Text("Vazgeç") } },
    )
  }
}

@Composable
private fun WeekendSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
  Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Explanation("Hafta sonu saatleri farklı", Modifier.weight(1f))
    Switch(checked, onCheckedChange = null)
  }
}
