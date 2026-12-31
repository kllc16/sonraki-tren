package com.sonrakitren.app.scan

import com.sonrakitren.app.schedule.MINUTES_PER_DAY
import com.sonrakitren.app.schedule.Timetable
import com.sonrakitren.app.schedule.formatTime
import com.sonrakitren.app.schedule.routesFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Tablolar TCDD PDF'inin düzeninde, küçültülmüş olarak kurulur: satır durak, sütun tren. */
class PdfTimetableParserTest {
  private val line = listOf("Kayaş", "Gazi Mahallesi", "Eryaman YHT", "Sincan")

  /** Her durak arası 10 dakika sürer. */
  private fun page(stations: List<String>, starts: List<Int>, days: String = "İÇİ"): List<TextBox> {
    fun word(text: String, x: Float, y: Float) = TextBox(text, x, y, text.length * 4f, 6f)
    fun name(text: String, y: Float) = text.split(" ").mapIndexed { i, part -> word(part, 60f + i * 30, y) }
    val header = name("TREN NO", 100f) + starts.indices.map { word("${20001 + it * 2}", 150f + it * 30, 100f) }
    val rows =
      stations.flatMapIndexed { row, station ->
        val y = 112f + row * 12
        // Gerçek dosyada durak adı ile saatlerin tabanı birebir aynı değildir.
        name(station, y - 0.12f) + starts.mapIndexed { i, start -> word(formatTime(start + row * 10), 150f + i * 30, y) }
      }
    return (header + rows + word("HAFTA", 700f, 400f) + word(days, 700f, 408f)).shuffled(kotlin.random.Random(1))
  }

  private fun pages(days: String = "İÇİ") =
    listOf(page(line, listOf(360, 375), days), page(line, listOf(1385, 1415), days), page(line.reversed(), listOf(365, 380), days), page(line.reversed(), listOf(1390, 1410), days))

  private fun times(vararg minutes: Int) = minutes.map { it % MINUTES_PER_DAY }

  @Test
  fun rowsAreStations_andPagesFollowEachOther() {
    val table = PdfTimetableParser.parse(pages()).weekday
    assertEquals(setOf("Kayaş", "Gazi Mahallesi", "Eryaman", "Sincan"), table.keys)
    assertEquals(mapOf("Sincan" to times(370, 385, 1395, 1425), "Kayaş" to times(385, 400, 1410, 1430)), table["Gazi Mahallesi"])
  }

  @Test
  fun afterMidnight_staysAtTheEndOfTheDay() {
    assertEquals(times(380, 395, 1405, 1435), PdfTimetableParser.parse(pages()).weekday.getValue("Eryaman")["Sincan"])
    assertEquals(times(385, 400, 1410, 1440), PdfTimetableParser.parse(listOf(page(line, listOf(385, 400)), page(line, listOf(1410, 1440)), page(line.reversed(), listOf(365)))).weekday.getValue("Kayaş")["Sincan"])
  }

  @Test
  fun lastStation_isArrivalOnly() {
    val timetable = PdfTimetableParser.parse(pages())
    assertEquals(times(390, 405, 1415, 1445), timetable.weekday.getValue("Sincan")["Sincan"])
    assertEquals(listOf("Kayaş"), timetable.routesFor("Sincan", emptyList()).map { it.direction })
  }

  @Test
  fun daysComeFromTheLabel() {
    assertEquals(Timetable(weekend = PdfTimetableParser.parse(pages()).weekday), PdfTimetableParser.parse(pages("SONU")))
  }

  private fun assertRejected(pages: List<List<TextBox>>) =
    assertEquals(ScanProblem.BadPdf, assertThrows(ScanException::class.java) { PdfTimetableParser.parse(pages) }.problem)

  @Test
  fun anythingUnexpected_isRejectedInsteadOfGuessed() {
    val good = pages()
    assertRejected(emptyList())
    assertRejected(good.take(2)) // tek yön
    assertRejected(good + pages("SONU")) // iki tarife karışık
    assertRejected(listOf(good[1], good[0]) + good.drop(2)) // sayfa sırası bozuk
    assertRejected(good.map { page -> page - page.first { it.text == "06:10" || it.text == "23:15" || it.text == "06:15" || it.text == "23:20" } }) // boş hücre
    assertRejected(listOf(good[0].map { if (it.text == "06:10") it.copy(text = "05:10") else it }) + good.drop(1)) // geri giden tren
    assertRejected(listOf(good[0].map { if (it.text == "06:10") it.copy(text = "-") else it }) + good.drop(1)) // geçmeyen durak
    assertRejected(listOf(page(line - "Gazi Mahallesi", listOf(360, 375))) + good.drop(1)) // eksik durak
  }
}
