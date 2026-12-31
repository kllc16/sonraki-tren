package com.sonrakitren.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.sonrakitren.app.schedule.Days
import com.sonrakitren.app.schedule.Route
import com.sonrakitren.app.schedule.Timetable
import com.sonrakitren.app.schedule.isAt

/** PDF'ten okunan tarifeden durak seçme. Seçilen durağın bütün yönleri kaydedilir. */
@Composable
fun StationScreen(timetable: Timetable, savedRoutes: List<Route>, onPick: (String) -> Unit, onAddPdf: () -> Unit, onLeave: () -> Unit, modifier: Modifier = Modifier) {
  BackHandler(onBack = onLeave)
  val stations = remember(timetable) { timetable.stations }
  // Surface, alttaki ekranların dokunuşları almasını engeller.
  Surface(modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
      Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(start = 24.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Durağını seç", Modifier.weight(1f), style = SignText, color = SignColors.Navy, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.02).em, fontWeight = FontWeight.Bold)
        SmallButton("Kapat", onLeave)
      }
      LazyColumn(
        Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
      ) {
        item {
          val loaded = timetable.days
          if (loaded != null) Explanation(loadedPdfs(loaded), Modifier.padding(bottom = 12.dp))
          if (loaded != Days.All) SmallButton(pdfButtonLabel(loaded), onAddPdf, Modifier.padding(bottom = 12.dp))
        }
        items(stations) { station ->
          Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = "Durağı ekle") { onPick(station) }.heightIn(min = 60.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(station, Modifier.weight(1f), style = SignText, color = SignColors.Navy, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            if (savedRoutes.any { it.isAt(station) }) Text("Kayıtlı, saatleri yenile", style = SignText, color = SignColors.Navy, fontSize = 16.sp)
          }
          HorizontalDivider()
        }
      }
    }
  }
}

/** Eksik günün PDF'i tek dokunuşla istenir; iki dosyayı birlikte seçmek gerekmez. */
internal fun pdfButtonLabel(loaded: Days?): String =
  when (loaded) {
    null -> "PDF tarifesi yükle"
    Days.Weekday, Days.Weekend -> "Öteki PDF'i de ekle"
    Days.All -> "Yeni PDF tarifesi yükle"
  }

internal fun loadedPdfs(loaded: Days): String =
  when (loaded) {
    Days.Weekday -> "Hafta içi tarifesi kaydedildi. Hafta sonu eksik: öteki PDF'i de seç, hangisi olduğunu uygulama anlar."
    Days.Weekend -> "Hafta sonu tarifesi kaydedildi. Hafta içi eksik: öteki PDF'i de seç, hangisi olduğunu uygulama anlar."
    Days.All -> "Hafta içi ve hafta sonu tarifesi yüklü. Hangi gündeysen o günün saatleri gösterilir."
  }
