package com.sonrakitren.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonrakitren.app.ScanState
import com.sonrakitren.app.scan.Certainty
import com.sonrakitren.app.scan.ScannedDirection
import com.sonrakitren.app.scan.gapsIn
import com.sonrakitren.app.schedule.Days
import com.sonrakitren.app.schedule.KnownDirections
import com.sonrakitren.app.schedule.Route
import com.sonrakitren.app.schedule.formatTime
import com.sonrakitren.app.schedule.properName
import com.sonrakitren.app.schedule.routeOf
import com.sonrakitren.app.schedule.serviceDayOf

/** Taranan bir yönün düzenlenebilir hali. */
private class DirectionDraft(scanned: ScannedDirection) {
  var name by mutableStateOf(scanned.direction.orEmpty())
  val table = TimesDraft(scanned.times)
  val confused = scanned.confused
  /** Tabelada iki yön varken yalnız birini isteyen ötekini çıkarır. */
  var left by mutableStateOf(false)
}

/** Fotoğraftan okunan saatlerin kaydedilmeden önce gözden geçirildiği ekran. */
@Composable
fun ReviewScreen(
  scan: ScanState.Review,
  savedRoutes: List<Route>,
  onSave: (List<Route>, Days) -> Unit,
  onCancel: () -> Unit,
  onTryAi: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val scanned = scan.tables.first()
  val drafts = remember(scan) { scanned.directions.map(::DirectionDraft) }
  var station by remember(scan) { mutableStateOf(scan.station) }
  var days by remember(scan) { mutableStateOf(scanned.days) }

  val kept = drafts.filter { !it.left }
  val guessed = kept.sumOf { draft -> draft.table.times.count { it.certainty != Certainty.Read } }
  val filled = kept.filter { it.table.times.isNotEmpty() }
  val stations = savedRoutes.map { it.station }
  val directions = savedRoutes.map { it.direction }
  val routes = filled.map { routeOf(properName(station, stations), properName(it.name, directions), it.table.minutesOfDay) }
  val missing =
    when {
      station.isBlank() -> "Durak adını yaz"
      filled.isEmpty() -> "En az bir saat ekle"
      filled.any { it.name.isBlank() } -> "Yön adını yaz"
      routes.distinctBy { it.id }.size < routes.size -> "İki yönün adı aynı olamaz"
      else -> null
    }

  // Her yön tabloda bir başlık, saatleri ve "Saat ekle" satırıdır; çıkarılanın yalnız başlığı kalır.
  fun rowOf(draft: DirectionDraft) = 1 + drafts.takeWhile { it != draft }.sumOf { if (it.left) 1 else it.table.times.size + 2 }
  val missingAt =
    when {
      station.isBlank() -> 0
      filled.isEmpty() -> rowOf(kept.first())
      else -> rowOf(filled.find { it.name.isBlank() } ?: filled.last())
    }

  TimesEditor(
    title = "Saatleri kontrol et",
    missing = missing,
    missingAt = missingAt,
    hasChanges = true,
    leaveWarning = "Bu fotoğraftan okunan saatler kaydedilmez.",
    onSave = { onSave(routes, days) },
    onLeave = onCancel,
    modifier = modifier,
  ) { onEdit ->
    fullRow {
      Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
        NameField("Durak", station, "Fotoğrafı çektiğin durak", stations) { station = it }
        DaysChoice(days, Modifier.padding(top = 12.dp)) { days = it }
        effectOfSaving(days, replacesSaved = routes.any { new -> savedRoutes.any { it.id == new.id } })?.let {
          Explanation(it, Modifier.padding(top = 12.dp))
        }
        Explanation(howItWasRead(scan.byAi, guessed, kept.sumOf { it.table.times.size }, scanned.skipped), Modifier.padding(top = 16.dp))
        if (scan.tables.size > 1) {
          Explanation("Tabelada iki ayrı tablo var. Bunu kaydedince sıradaki gelir.", Modifier.padding(top = 12.dp))
        }
        if (!scan.byAi) SmallButton("Çok yanlış varsa yapay zekâ ile dene", onTryAi, Modifier.padding(top = 12.dp))
      }
    }
    drafts.forEach { draft ->
      fullRow { DirectionBand(draft, directions, canLeave = kept.size > 1) }
      if (!draft.left) timeTable(draft.table, onEdit)
    }
  }
}

private fun howItWasRead(byAi: Boolean, guessed: Int, all: Int, skipped: Int): String =
  if (!byAi) {
    when {
      guessed == 0 -> "Saatleri tabelayla karşılaştır. Yanlış olanın üstüne dokunup düzelt."
      guessed * 4 > all -> "Fotoğraf zor okundu, $guessed saat tahmin edildi. Tabelayı daha yakından yeniden çekersen daha doğru okunur."
      else -> "$guessed saat net okunamadı, sefer aralığından tahmin edildi. Sarı olanları kontrol et, yanlışsa üstüne dokun."
    }
  } else {
    // Yapay zekâ yanlış okuduğunda da emin görünebilir; kontrolü kullanıcıya bırakmak şart.
    listOfNotNull(
        "Bu saatleri yapay zekâ okudu, yanılmış olabilir. Kaydetmeden önce tabelayla karşılaştır.",
        "$guessed saati net göremedi, onları sarı işaretledi.".takeIf { guessed > 0 },
        "$skipped yazı saate benzemediği için alınmadı.".takeIf { skipped > 0 },
      )
      .joinToString(" ")
  }

private fun effectOfSaving(days: Days, replacesSaved: Boolean): String? =
  when (days) {
    Days.All -> if (replacesSaved) "Bu durağın kayıtlı saatlerinin yerine geçer." else null
    Days.Weekday ->
      if (replacesSaved) "Hafta sonu saatleri değişmez."
      else "Hafta sonu tabelasını ekleyene kadar hafta sonu da bu saatler gösterilir."
    Days.Weekend ->
      if (replacesSaved) "Hafta içi saatleri değişmez."
      else "Hafta içi tabelasını ekleyene kadar hafta içi de bu saatler gösterilir."
  }

@Composable
private fun DaysChoice(selected: Days, modifier: Modifier = Modifier, onSelect: (Days) -> Unit) {
  val labels = listOf(Days.All to "Her gün", Days.Weekday to "Hafta içi", Days.Weekend to "Hafta sonu")
  SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
    labels.forEachIndexed { index, (days, label) ->
      SegmentedButton(
        selected = days == selected,
        onClick = { onSelect(days) },
        shape = SegmentedButtonDefaults.itemShape(index, labels.size),
        icon = {},
      ) {
        Text(label, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 18.sp))
      }
    }
  }
}

/** Yönün başlığı, adı ve varsa uyarısı. Ad hep yazılabilir durur; kırpılmış fotoğrafta başlık okunamaz. */
@Composable
private fun DirectionBand(draft: DirectionDraft, savedDirections: List<String>, canLeave: Boolean) {
  Column(Modifier.padding(bottom = 8.dp)) {
    val name = if (draft.name.isBlank()) "Bu hangi yön?" else "${draft.name.trim()} yönü"
    TableBand(name, draft.table.times.size, faded = draft.left) {
      if (draft.left) SmallButton("Geri al", { draft.left = false }) else if (canLeave) SmallButton("Çıkar", { draft.left = true })
    }
    if (!draft.left) {
      Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NameField("Yön", draft.name, "Trenin gittiği yer", savedDirections + KnownDirections) { draft.name = it }
        warningFor(draft)?.let { CheckNote(it) }
      }
    }
  }
}

private fun warningFor(draft: DirectionDraft): String? {
  if (draft.confused) return "Bu tabelanın düzeni tanınmadı, saatler karışmış olabilir. Tek yönü kırpıp yeniden dene ya da yapay zekâyı kullan."
  val gaps = gapsIn(serviceDayOf(draft.table.minutesOfDay))
  if (!gaps.any) return null
  val seen =
    listOfNotNull(
      gaps.lateStart?.let { "ilk tren ${formatTime(it)}" },
      gaps.hole?.let { (from, to) -> "${formatTime(from)} ile ${formatTime(to)} arası boş" },
      gaps.earlyEnd?.let { "son tren ${formatTime(it)}" },
    )
  return "Fotoğrafa göre ${seen.joinToString(", ")}. Tabelada daha fazla saat varsa tamamını yeniden çek."
}
