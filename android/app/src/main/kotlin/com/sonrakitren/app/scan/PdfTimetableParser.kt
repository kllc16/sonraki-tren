package com.sonrakitren.app.scan

import com.sonrakitren.app.schedule.MINUTES_PER_DAY
import com.sonrakitren.app.schedule.StationTimes
import com.sonrakitren.app.schedule.Timetable
import com.sonrakitren.app.schedule.nameKey
import com.sonrakitren.app.schedule.properName
import com.sonrakitren.app.schedule.serviceDayOf

/**
 * TCDD'nin Başkentray PDF'ini okur. Tabeladan farkı: her satır bir durak, her sütun bir trendir.
 *
 * Yazı PDF'in içinden geldiği için tahmin yapılmaz. Tablo beklenen düzende değilse yarım tarife vermek yerine
 * [ScanProblem.BadPdf] ile durur.
 */
object PdfTimetableParser {
  private class Row(val station: String, val times: List<Int>)

  private class Block(val trains: Int) {
    val rows = mutableListOf<Row>()
  }

  /** [pages]: her sayfanın yatay kelimeleri. */
  fun parse(pages: List<List<TextBox>>): Timetable {
    val times = timesIn(blocksOf(pages))
    return if (isWeekend(pages.flatten())) Timetable(weekend = times) else Timetable(weekday = times)
  }

  private fun isWeekend(words: List<TextBox>): Boolean {
    val keys = words.map { nameKey(it.text) }.toSet()
    val weekend = "sonu" in keys
    demand(weekend != ("ici" in keys)) { "Hafta içi mi hafta sonu mu olduğu anlaşılamadı" }
    return weekend
  }

  /** Her tablo "TREN NO" satırıyla başlar. */
  private fun blocksOf(pages: List<List<TextBox>>): List<Block> {
    val blocks = mutableListOf<Block>()
    for (row in pages.flatMap(::rowsOf)) {
      val words = row.map { it.text.trim() }
      if (words.take(2).map(::nameKey) == listOf("tren", "no")) {
        blocks += Block(trains = words.size - 2)
        continue
      }
      val times = words.mapNotNull(::minuteOf)
      if (times.isEmpty()) continue
      val name = words.takeWhile { minuteOf(it) == null }.joinToString(" ")
      val block = blocks.lastOrNull()
      demand(block != null && name.isNotEmpty()) { "Tablo dışında saat var: $words" }
      // Boş ya da okunamayan bir hücre, sonraki saatleri yanlış trene kaydırırdı.
      demand(words.size == name.split(" ").size + times.size && times.size == block!!.trains) { "$name: ${times.size} saat, ${block?.trains} tren" }
      block!!.rows += Row(properName(name), times)
    }
    return blocks
  }

  private fun timesIn(blocks: List<Block>): StationTimes {
    // Tren son durağa doğru gider: tablonun son satırı yönün adıdır.
    blocks.forEach(::check)
    val byDirection = blocks.groupBy { it.rows.last().station }
    demand(byDirection.size == 2) { "İki yön bekleniyordu: ${byDirection.keys}" }
    val (one, other) = byDirection.values.map { it.first().rows.map(Row::station) }
    demand(one == other.reversed()) { "İki yönün durakları farklı" }

    val result = linkedMapOf<String, MutableMap<String, List<Int>>>()
    for ((direction, parts) in byDirection) {
      val stations = parts.first().rows.map(Row::station)
      demand(parts.all { part -> part.rows.map(Row::station) == stations }) { "$direction: tabloların durakları farklı" }
      // Son durağın saatleri varıştır: adı yönün adıyla aynıdır, oradan binilmez.
      for ((index, station) in stations.withIndex()) {
        val times = parts.flatMap { it.rows[index].times }
        demand(times.inOrder()) { "$station, $direction yönü: saatler sırayla ilerlemiyor" }
        result.getOrPut(station) { linkedMapOf() }[direction] = times
      }
    }
    return result
  }

  private fun check(block: Block) {
    val stations = block.rows.map(Row::station)
    demand(stations.size >= 2 && stations.distinct().size == stations.size) { "Durak satırları eksik ya da tekrarlı: $stations" }
    // Her tren duraktan durağa ilerler; satırlar karışsaydı bu bozulurdu.
    for (train in 0 until block.trains) demand(block.rows.map { it.times[train] }.inOrder()) { "${train + 1}. tren geri gidiyor" }
  }

  private fun List<Int>.inOrder() = serviceDayOf(this).map { it % MINUTES_PER_DAY } == this

  /** Aynı satırdaki yazıların tabanı birkaç onda bir nokta oynayabilir. */
  private fun rowsOf(words: List<TextBox>): List<List<TextBox>> {
    val rows = mutableListOf<MutableList<TextBox>>()
    for (word in words.sortedBy { it.centerY }) {
      val row = rows.lastOrNull()?.takeIf { word.centerY - it.first().centerY < word.height * 0.5f }
      if (row != null) row += word else rows += mutableListOf(word)
    }
    return rows.map { row -> row.sortedBy { it.left } }
  }

  private val timePattern = Regex("""([01]\d|2[0-3]):([0-5]\d)""")

  private fun minuteOf(text: String): Int? = timePattern.matchEntire(text)?.destructured?.let { (hour, minute) -> hour.toInt() * 60 + minute.toInt() }

  private inline fun demand(ok: Boolean, detail: () -> String) {
    if (!ok) throw ScanException(ScanProblem.BadPdf, detail())
  }
}
