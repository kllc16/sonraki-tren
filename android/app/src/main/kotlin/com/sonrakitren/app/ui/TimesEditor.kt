package com.sonrakitren.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.sonrakitren.app.scan.Certainty
import com.sonrakitren.app.scan.SolvedTime
import com.sonrakitren.app.schedule.MINUTES_PER_DAY
import com.sonrakitren.app.schedule.formatTime
import com.sonrakitren.app.schedule.serviceDayOf
import com.sonrakitren.app.schedule.suggestedNames
import kotlinx.coroutines.launch

/** Bir tablonun düzenlenebilir hali. */
class TimesDraft(initial: List<SolvedTime>) {
  val times = mutableStateListOf<SolvedTime>().apply { addAll(initial.inServiceOrder()) }
  val minutesOfDay: List<Int>
    get() = times.map { it.minuteOfDay }

  fun replace(old: SolvedTime?, minuteOfDay: Int?) {
    val kept = times.filter { it != old && it.minuteOfDay != minuteOfDay }
    val changed = listOfNotNull(minuteOfDay?.let { SolvedTime(it, Certainty.Read) })
    times.clear()
    times += (kept + changed).inServiceOrder()
  }

  private fun List<SolvedTime>.inServiceOrder(): List<SolvedTime> {
    val byMinute = associateBy { it.minuteOfDay }
    return serviceDayOf(byMinute.keys).map { byMinute.getValue(it % MINUTES_PER_DAY) }
  }
}

/** Dokunulan saat; [time] null ise yeni saat ekleniyor. */
class TimeEdit(val draft: TimesDraft, val time: SolvedTime?)

private const val COLUMNS = 4

/** Saatlerin düzeltildiği tam ekranların ortak çatısı: başlık, kaydırılan tablo, altta Kaydet. */
@Composable
fun TimesEditor(
  title: String,
  /** Kaydetmeye engel olan eksik; null ise kaydedilebilir. */
  missing: String?,
  /** Eksiğin tablodaki satırı; alttaki düğme oraya götürür. */
  missingAt: Int,
  hasChanges: Boolean,
  leaveWarning: String,
  onSave: () -> Unit,
  onLeave: () -> Unit,
  modifier: Modifier = Modifier,
  content: LazyGridScope.(onEdit: (TimeEdit) -> Unit) -> Unit,
) {
  var edit by remember { mutableStateOf<TimeEdit?>(null) }
  var askToLeave by remember { mutableStateOf(false) }
  val leave = { if (hasChanges) askToLeave = true else onLeave() }
  BackHandler(onBack = leave)
  val grid = rememberLazyGridState()
  val scope = rememberCoroutineScope()
  val blank = remember { BlankField() }

  // Surface, alttaki ekranların dokunuşları almasını engeller.
  Surface(modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().imePadding()) {
      Row(
        Modifier.fillMaxWidth()
          .windowInsetsPadding(WindowInsets.statusBars)
          .padding(start = 24.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(title, Modifier.weight(1f), style = SignText, color = SignColors.Navy, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.02).em, fontWeight = FontWeight.Bold)
        SmallButton("Vazgeç", leave)
      }
      CompositionLocalProvider(LocalBlankField provides blank) {
        LazyVerticalGrid(GridCells.Fixed(COLUMNS), Modifier.weight(1f).fillMaxWidth(), grid, contentPadding = PaddingValues(horizontal = 16.dp)) { content { edit = it } }
      }
      Button(
        // Eksik varken sönük durup susmaz; eksik olan yere götürür.
        onClick = {
          if (missing == null) onSave()
          else
            scope.launch {
              grid.animateScrollToItem(missingAt)
              blank.wanted = true
            }
        },
        colors = if (missing == null) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
        shape = RoundedCornerShape(18.dp),
        modifier =
          Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .heightIn(min = 64.dp),
      ) {
        Text(missing ?: "Kaydet")
      }
    }
  }

  edit?.let { current ->
    TimeDialog(
      time = current.time,
      onDone = { minute ->
        current.draft.replace(current.time, minute)
        edit = null
      },
      onDelete = {
        current.draft.replace(current.time, null)
        edit = null
      },
      onDismiss = { edit = null },
    )
  }

  if (askToLeave) {
    AlertDialog(
      onDismissRequest = { askToLeave = false },
      title = { Text("Kaydetmeden çıkılsın mı?") },
      text = { Text(leaveWarning) },
      confirmButton = { TextButton(onLeave, colors = ButtonDefaults.textButtonColors(contentColor = SignColors.Red)) { Text("Çık") } },
      dismissButton = { TextButton({ askToLeave = false }) { Text("Geri dön") } },
    )
  }
}

/** Boş bırakılan ad kutusuna imleci koydurur. */
private class BlankField {
  var wanted by mutableStateOf(false)
}

private val LocalBlankField = staticCompositionLocalOf { BlankField() }

/** Tablonun bütün genişliğini kaplayan satır. */
fun LazyGridScope.fullRow(content: @Composable () -> Unit) = item(span = { GridItemSpan(COLUMNS) }) { content() }

fun LazyGridScope.timeTable(draft: TimesDraft, onEdit: (TimeEdit) -> Unit) {
  items(draft.times) { time -> TimeCell(time) { onEdit(TimeEdit(draft, time)) } }
  fullRow {
    Box(Modifier.padding(start = 4.dp, top = 8.dp, bottom = 32.dp)) { SmallButton("Saat ekle", { onEdit(TimeEdit(draft, null)) }) }
  }
}

/** Bir tablonun başlığı: tren ekranındaki durak halkası ve yön adı. */
@Composable
fun TableBand(title: String, count: Int, modifier: Modifier = Modifier, faded: Boolean = false, action: @Composable RowScope.() -> Unit = {}) {
  Row(modifier.fillMaxWidth().padding(horizontal = 4.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
    val fade = Modifier.alpha(if (faded) 0.4f else 1f)
    Box(fade.size(26.dp).border(7.dp, SignColors.Navy, CircleShape))
    Column(fade.weight(1f).padding(horizontal = 14.dp)) {
      Text(title, style = SignText, color = SignColors.Navy, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
      Text("$count sefer", style = SignText, color = SignColors.Navy, fontSize = 16.sp)
    }
    action()
  }
}

/** Kullanıcının bakması gereken şey. Sarı, tahmin edilen saatlerle aynı anlamda: "burayı kontrol et". */
@Composable
fun CheckNote(text: String, modifier: Modifier = Modifier) {
  Explanation(text, modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SignColors.Yellow).padding(horizontal = 14.dp, vertical = 12.dp))
}

/** Ekrandaki açıklama metni. */
@Composable
fun Explanation(text: String, modifier: Modifier = Modifier) {
  Text(text, modifier, style = SignText, color = SignColors.Navy, fontSize = 18.sp, lineHeight = 25.sp)
}

@Composable
fun NameField(label: String, value: String, hint: String, quick: List<String>, onChange: (String) -> Unit) {
  val focusManager = LocalFocusManager.current
  val blank = LocalBlankField.current
  val focus = remember { FocusRequester() }
  LaunchedEffect(blank.wanted) {
    if (blank.wanted && value.isBlank()) {
      focus.requestFocus()
      blank.wanted = false
    }
  }
  Column {
    OutlinedTextField(
      value = value,
      onValueChange = onChange,
      label = { Text(label) },
      placeholder = { Text(hint) },
      singleLine = true,
      keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
      modifier = Modifier.fillMaxWidth().focusRequester(focus),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      suggestedNames(value, quick).forEach { name ->
        SuggestionChip(
          {
            onChange(name)
            focusManager.clearFocus()
          },
          { Text(name, color = SignColors.Navy, fontSize = 18.sp) },
        )
      }
    }
  }
}

@Composable
private fun TimeCell(time: SolvedTime, onClick: () -> Unit) {
  val guessed = time.certainty != Certainty.Read
  val text = formatTime(time.minuteOfDay)
  Box(
    Modifier.padding(4.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(if (guessed) SignColors.Yellow else SignColors.Mist)
      .clickable(onClickLabel = "Düzelt", onClick = onClick)
      .heightIn(min = 48.dp)
      .semantics { if (guessed) contentDescription = "$text, tahmin edildi" },
    contentAlignment = Alignment.Center,
  ) {
    Text(text, style = SignText, color = SignColors.Navy, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1)
  }
}

/** Yazılan rakamları "06:24" biçimine getirir; iki noktayı kullanıcı yazmaz. */
internal fun formatTyped(text: String): String {
  val digits = text.filter { it in '0'..'9' }.take(4)
  return if (digits.length > 2) digits.take(2) + ":" + digits.drop(2) else digits
}

/** Saat tam ve geçerli değilse null döner; eksik dakika 00 sayılmaz. */
internal fun typedMinuteOfDay(text: String): Int? {
  val digits = text.filter { it in '0'..'9' }
  if (digits.length != 4) return null
  val hour = digits.take(2).toInt()
  val minute = digits.drop(2).toInt()
  return if (hour < 24 && minute < 60) hour * 60 + minute else null
}

@Composable
internal fun TimeDialog(
  time: SolvedTime?,
  onDone: (Int) -> Unit,
  onDelete: (() -> Unit)?,
  onDismiss: () -> Unit,
  title: String = if (time == null) "Saat ekle" else "Saati düzelt",
  label: String = "Kalkış saati",
  action: String = if (time == null) "Ekle" else "Düzelt",
) {
  // Açılınca eski saat seçili gelir; dört rakam yazmak yeter.
  var typed by remember {
    val text = time?.let { formatTime(it.minuteOfDay) }.orEmpty()
    mutableStateOf(TextFieldValue(text, TextRange(0, text.length)))
  }
  val minuteOfDay = typedMinuteOfDay(typed.text)
  val impossible = minuteOfDay == null && typed.text.length == 5
  val focus = remember { FocusRequester() }
  LaunchedEffect(Unit) { focus.requestFocus() }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      OutlinedTextField(
        value = typed,
        onValueChange = { new ->
          val text = formatTyped(new.text)
          typed = if (text == new.text) new else TextFieldValue(text, TextRange(text.length))
        },
        label = { Text(label) },
        placeholder = { Text("Örneğin 18:46", fontSize = 24.sp) },
        supportingText = { Text(if (impossible) "Böyle bir saat yok." else "Dört rakam yaz: 1846") },
        isError = impossible,
        singleLine = true,
        textStyle = SignText.copy(color = SignColors.Navy, fontSize = 40.sp, fontWeight = FontWeight.Bold),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions { minuteOfDay?.let(onDone) },
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
      )
    },
    confirmButton = {
      TextButton({ minuteOfDay?.let(onDone) }, enabled = minuteOfDay != null) { Text(action) }
    },
    dismissButton = {
      Row {
        if (time != null && onDelete != null) {
          TextButton(onDelete, colors = ButtonDefaults.textButtonColors(contentColor = SignColors.Red)) { Text("Sil") }
        }
        TextButton(onDismiss) { Text("Vazgeç") }
      }
    },
  )
}
