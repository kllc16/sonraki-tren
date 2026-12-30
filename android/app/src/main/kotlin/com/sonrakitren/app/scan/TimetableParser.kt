package com.sonrakitren.app.scan

import com.sonrakitren.app.schedule.nameKey
import com.sonrakitren.app.schedule.properName
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/** Yazı okuyucunun bulduğu bir parça ve fotoğraftaki yeri (piksel). */
data class TextBox(val text: String, val left: Float, val top: Float, val width: Float, val height: Float) {
  val centerX
    get() = left + width / 2

  val centerY
    get() = top + height / 2
}

/** Tabeladaki tek yön. Başlığı okunamadıysa [direction] null olur ve kullanıcıya sorulur. */
data class ScannedDirection(
  val direction: String?,
  val times: List<SolvedTime>,
  /** Saatler ne sütun ne satır boyunca ilerliyor: tablo tanınmayan bir düzende, sonuca güvenilmez. */
  val confused: Boolean = false,
)

/** Dağınık yazı parçalarını sütunlara, sütunları yönlere ayırır. */
object TimetableParser {
  private class Cell(val box: TextBox, val reading: Reading)

  fun parse(boxes: List<TextBox>): List<ScannedDirection> {
    val cells = boxes.mapNotNull { box -> readTime(box.text)?.let { Cell(box, it) } }
    if (cells.isEmpty()) return emptyList()
    val columns = columnsOf(cells)
    val groups = directionsOf(columns)
    val names = namesOf(groups, headersOf(boxes).sortedBy { it.second })
    return groups.mapIndexed { index, group -> solved(names[index], group) }
  }

  /** Tabelaların çoğu sütun sütun ilerler, bazıları satır satır. Hangisinde saat daha az geri gidiyorsa o düzendir. */
  private fun solved(name: String?, columns: List<List<Cell>>): ScannedDirection {
    val byColumn = columns.flatten().map { it.reading }
    val byRow = (0 until columns.maxOf { it.size }).flatMap { row -> columns.mapNotNull { it.getOrNull(row)?.reading } }
    val rowsRunOn = stepsBack(byRow) < stepsBack(byColumn)
    // Gece yarısı bir kez, yanlış okunan birkaç hane de birkaç kez geri götürebilir.
    if (minOf(stepsBack(byRow), stepsBack(byColumn)) > maxOf(2, byColumn.size / 10)) {
      val asRead = byColumn.filter { it.isComplete }.flatMap { SequenceSolver.solve(listOf(it)) }
      return ScannedDirection(name, asRead.distinctBy { it.minuteOfDay }, confused = true)
    }
    return ScannedDirection(name, SequenceSolver.solve(if (rowsRunOn) byRow else sequenceOf(columns)))
  }

  private fun stepsBack(readings: List<Reading>) = readings.filter { it.isComplete }.zipWithNext().count { (a, b) -> b.digits <= a.digits }

  /** Başlık ve yön sayısı tutmuyorsa (kırpılmış fotoğraf) her başlık, üstünde durduğu saatlere gider. */
  private fun namesOf(groups: List<List<List<Cell>>>, headers: List<Pair<String, Float>>): List<String?> {
    if (headers.size == groups.size) return headers.map { it.first }
    val starts = groups.map { group -> group.first().minOf { it.box.left } }
    val owners = headers.groupBy({ (_, left) -> starts.indexOfLast { it <= left }.coerceAtLeast(0) }, { it.first })
    return groups.indices.map { owners[it]?.singleOrNull() }
  }

  private val timePattern = Regex("""([0-2]\d)[:.;,]?(\d{2})""")
  private val cutTimePattern = Regex("""([0-2]\d)[:.;,](\d)""")
  private val shortHourPattern = Regex("""(\d)[:.;,](\d{2})""")
  private val minutesPattern = Regex(""":(\d{2})""")

  internal fun readTime(raw: String): Reading? {
    // Rakama benzeyen harfler yalnızca parça bir saate benziyorsa çevrilir.
    // Kâğıt kıvrımı ya da kenar gölgesi saatin ucunda nokta, tire gibi okunabiliyor: "17:46."
    val whole = raw.map { lookalikes[it] ?: it }.joinToString("")
    val text = whole.trim { !it.isLetterOrDigit() }
    timePattern.matchEntire(text)?.let { return Reading(it.groupValues[1] + it.groupValues[2]) }
    cutTimePattern.matchEntire(text)?.let { return Reading(it.groupValues[1] + it.groupValues[2] + "?") }
    // "6:12" sabahtır; "1:42" ise baştan kesilmiş 11:42 de olabilir, sefer aralığı karar verir.
    shortHourPattern.matchEntire(text)?.let {
      val (hour, minute) = it.destructured
      // Kenarda yarım kalan rakam harf gibi okunur ("S:24" aslında 6:24'tü); ona güvenilmez.
      val clear = raw.first { char -> char.isLetterOrDigit() }.isDigit()
      return Reading((if (!clear) "??" else if (hour > "2") "0$hour" else "?$hour") + minute)
    }
    // Kırparken saatin başı kesilmiş: ":12".
    minutesPattern.matchEntire(whole.trim())?.let { return Reading("??" + it.groupValues[1]) }
    return null
  }

  private val lookalikes = mapOf('O' to '0', 'o' to '0', 'l' to '1', 'I' to '1', 'S' to '5', 'B' to '8')

  /**
   * Alt alta duran saatleri zincirler. Her satır yalnızca bir üsttekiyle karşılaştırıldığı için
   * eğik çekilmiş fotoğrafta sütunun yavaş yavaş kayması sorun olmaz.
   */
  private fun columnsOf(cells: List<Cell>): List<List<Cell>> {
    val width = cells.map { it.box.width }.median()
    val height = cells.map { it.box.height }.median()
    val columns = mutableListOf<MutableList<Cell>>()
    for (cell in cells.sortedBy { it.box.centerY }) {
      // Kenarı kesik saatler dar olduğundan merkez yerine sol kenar karşılaştırılır.
      val column =
        columns
          .filter {
            val gap = cell.box.top - it.last().box.top
            // Parlama birkaç satırı silmiş olabilir. Saat ilerliyorsa aynı sütundur, geri gidiyorsa alttaki başka tablo.
            gap in height * 0.5f..height * 4.5f || (gap in height * 4.5f..height * 14f && cell.reading.isComplete && cell.reading.digits > it.last().reading.digits)
          }
          .minByOrNull { (it.last().box.left - cell.box.left).absoluteValue }
          ?.takeIf { (it.last().box.left - cell.box.left).absoluteValue < width * 0.5f }
      if (column != null) column += cell else columns += mutableListOf(cell)
    }
    return columns.filter { it.size >= 3 }.sortedBy { column -> column.map { it.box.left }.average() }
  }

  /** Aynı yönün sütunları gün içinde ilerler; saat başa sardığında yeni yön başlar. */
  private fun directionsOf(columns: List<List<Cell>>): List<List<List<Cell>>> {
    val groups = mutableListOf<MutableList<List<Cell>>>()
    var previousStart = "9999"
    for (column in columns) {
      val start = column.first().reading.digits
      if (groups.isEmpty() || start <= previousStart) groups += mutableListOf(column) else groups.last() += column
      previousStart = start
    }
    return groups
  }

  /** Sütunları sırayla birbirine bağlar; bir sütunun sonunda ya da ötekinin başında kesilmiş bir satır olabilir. */
  private fun sequenceOf(columns: List<List<Cell>>): List<SequenceItem> =
    columns.flatMapIndexed { index, column ->
      if (index == 0) withMissingRows(column)
      else {
        val before = columns[index - 1]
        // Yandaki sütun daha aşağı iniyorsa burada bir satırın kaybolmuş olması daha olası.
        val lowest = columns.filterIndexed { i, _ -> i != index - 1 }.maxOf { it.last().box.top }
        val looksCut = lowest - before.last().box.top > before.last().box.height * 0.8f
        listOf(PossibleGap(if (looksCut) LIKELY_GAP else UNLIKELY_GAP)) + withMissingRows(column)
      }
    }

  private const val LIKELY_GAP = 0.5
  private const val UNLIKELY_GAP = 1.5
  private const val MAX_FILLED_ROWS = 3

  /** Satır aralığında boşluk varsa okunamayan saat için yer açar. */
  private fun withMissingRows(column: List<Cell>): List<Reading> {
    val gaps = column.zipWithNext { a, b -> b.box.top - a.box.top }
    if (gaps.isEmpty()) return column.map { it.reading }
    val rowHeight = gaps.median()
    return column.flatMapIndexed { index, cell ->
      val skipped = if (index == 0) 0 else (gaps[index - 1] / rowHeight).roundToInt() - 1
      // Daha büyük boşluk doldurulmaz, kullanıcıya söylenir: bu kadar treni tahmin etmek uydurmak olur.
      List(if (skipped in 1..MAX_FILLED_ROWS) skipped else 0) { Reading.Missing } + cell.reading
    }
  }

  private val directionWord = Regex("""y[o0]n[ui]""")
  private val turkish = java.util.Locale.forLanguageTag("tr")

  /** "KAYAŞ YÖNÜ" başlıklarını, tek parça ya da iki ayrı kelime olarak okunmuş olsa da bulur. */
  private fun headersOf(boxes: List<TextBox>): List<Pair<String, Float>> =
    boxes.flatMap { box ->
      val words = box.text.trim().split(Regex("\\s+"))
      words.mapIndexedNotNull { index, word ->
        if (!directionWord.matches(nameKey(word))) return@mapIndexedNotNull null
        val name = if (index > 0) words[index - 1] else wordBefore(box, boxes)
        name?.let { titleCase(it) to box.left + box.width * index / words.size }
      }
    }

  private fun wordBefore(box: TextBox, boxes: List<TextBox>): String? =
    boxes
      .filter { it !== box && it.centerX < box.centerX && (it.centerY - box.centerY).absoluteValue < box.height }
      .filter { word -> word.text.all(Char::isLetter) && box.left - (word.left + word.width) < box.height * 2 }
      .maxByOrNull { it.centerX }
      ?.text

  private fun titleCase(word: String) = properName(word.lowercase(turkish).replaceFirstChar { it.titlecase(turkish) })

  private fun List<Float>.median(): Float = sorted()[size / 2]
}
