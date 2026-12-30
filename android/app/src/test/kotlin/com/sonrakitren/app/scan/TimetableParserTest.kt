package com.sonrakitren.app.scan

import com.sonrakitren.app.schedule.MINUTES_PER_DAY
import com.sonrakitren.app.schedule.Route
import com.sonrakitren.app.schedule.SampleRoutes
import com.sonrakitren.app.schedule.formatTime
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

/** Girdiler, örnek tabela fotoğrafının iki farklı okuyucudan çıkan gerçek sonuçlarıdır. */
class TimetableParserTest {
  private val boxes = load("havaduragi-ocr.tsv")
  private val mlKitBoxes = load("havaduragi-mlkit.tsv")

  private fun load(name: String) =
    javaClass.getResource("/$name")!!.readText().trim().lines().map { line ->
      val cells = line.split("\t")
      TextBox(cells[5], cells[0].toFloat(), cells[1].toFloat(), cells[2].toFloat(), cells[3].toFloat())
    }

  private fun Route.minutes() = weekday!!.map { it % MINUTES_PER_DAY }

  private fun List<ScannedDirection>.assertMatchesSign() {
    assertEquals(SampleRoutes.map { it.minutes() }, map { d -> d.times.map { it.minuteOfDay } })
  }

  @Test
  fun samplePhoto_isReadCompletely() {
    val result = TimetableParser.parse(boxes)
    result.assertMatchesSign()
    assertEquals(listOf("Kayaş", "Sincan"), result.map { it.direction })
  }

  @Test
  fun samplePhoto_marksOnlyRepairedTimes() {
    val (kayas, sincan) = TimetableParser.parse(boxes)
    fun ScannedDirection.with(c: Certainty) = times.filter { it.certainty == c }.map { formatTime(it.minuteOfDay) }
    assertEquals(73, kayas.with(Certainty.Read).size)
    assertEquals(listOf("17:58", "18:10", "18:22", "18:34", "18:46", "18:58"), sincan.with(Certainty.Completed))
    assertEquals(listOf("19:22"), sincan.with(Certainty.Corrected))
  }

  @Test
  fun mlKitOutput_isReadCompletely() {
    val result = TimetableParser.parse(mlKitBoxes)
    result.assertMatchesSign()
    assertEquals(listOf("Kayaş", "Sincan"), result.map { it.direction })
  }

  @Test
  fun rowCutOffAtColumnEnd_isFilledIn() {
    for (source in listOf(boxes, mlKitBoxes)) {
      val result = TimetableParser.parse(source.filterNot { it.text.startsWith("17:46") })
      result.assertMatchesSign()
      assertEquals(Certainty.Completed, result[1].times.single { formatTime(it.minuteOfDay) == "17:46" }.certainty)
    }
    TimetableParser.parse(mlKitBoxes.filterNot { it.text == "11:27" }).assertMatchesSign()
    TimetableParser.parse(mlKitBoxes.filterNot { it.text == "12:07" }).assertMatchesSign()
  }

  @Test
  fun missedRow_isFilledIn() {
    TimetableParser.parse(boxes.filterNot { it.text == "13:42" || it.text == "08:13" }).assertMatchesSign()
  }

  @Test
  fun wrongHourDigit_isCorrected() {
    TimetableParser.parse(boxes.map { if (it.text == "08:12") it.copy(text = "06:12") else it }).assertMatchesSign()
  }

  @Test
  fun tiltedPhoto_keepsColumns() {
    for (degrees in listOf(-6.0, -3.0, 3.0, 6.0)) {
      val a = Math.toRadians(degrees)
      val tilted =
        boxes.map {
          it.copy(
            left = (it.left * cos(a) - it.top * sin(a)).toFloat(),
            top = (it.left * sin(a) + it.top * cos(a)).toFloat(),
          )
        }
      TimetableParser.parse(tilted).assertMatchesSign()
    }
  }

  @Test
  fun hiddenLastDigits_areRecovered() {
    val random = Random(1)
    repeat(3) {
      TimetableParser.parse(
          boxes.map { if (it.text.length == 5 && ':' in it.text && random.nextFloat() < 0.2f) it.copy(text = it.text.dropLast(1)) else it }
        )
        .assertMatchesSign()
    }
  }

  @Test
  fun separateHeaderWords_andLookalikeLetters() {
    val split =
      boxes.flatMap {
        if (it.text.endsWith(" YÖNÜ")) {
          val half = it.width / 2
          listOf(it.copy(text = it.text.substringBefore(' '), width = half - 5), it.copy(text = "YÖNÜ", left = it.left + half, width = half))
        } else listOf(it)
      }
    assertEquals(listOf("Kayaş", "Sincan"), TimetableParser.parse(split).map { it.direction })
    assertEquals(Reading("0812"), TimetableParser.readTime("O8:12"))
    assertEquals(Reading("1746"), TimetableParser.readTime("17:46."))
    assertEquals(null, TimetableParser.readTime("LALE"))
  }

  @Test
  fun photoWithoutTimes_givesNothing() {
    assertEquals(emptyList<ScannedDirection>(), TimetableParser.parse(boxes.filter { ':' !in it.text }))
  }

  private val kayas = SampleRoutes[0].minutes()

  /** Saatleri verilen satır ve sütun düzeniyle dizer. */
  private fun sheet(times: List<Int>, place: (Int) -> Pair<Int, Int>, text: (Int) -> String = ::formatTime) =
    times.mapIndexed { i, minute -> place(i).let { (row, column) -> TextBox(text(minute), 60f + column * 150, 100f + row * 60, 90f, 30f) } }

  private fun List<ScannedDirection>.assertKayasOnly() = assertEquals(listOf(kayas), map { d -> d.times.map { it.minuteOfDay } })

  @Test
  fun croppedToOneDirection_withAndWithoutHeader() {
    val left = mlKitBoxes.filter { it.left < 620 }
    TimetableParser.parse(left).run { assertKayasOnly(); assertEquals("Kayaş", single().direction) }
    TimetableParser.parse(left.filter { TimetableParser.readTime(it.text) != null }).run { assertKayasOnly(); assertEquals(null, single().direction) }
  }

  @Test
  fun misreadHeader_isStillFound() {
    val boxes = mlKitBoxes.map { if (it.text.startsWith("YÖN")) it.copy(text = "YÔNÜ") else if (it.text == "KAYAŞ") it.copy(text = "KAYAS") else it }
    assertEquals(listOf("Kayaş", "Sincan"), TimetableParser.parse(boxes).map { it.direction })
  }

  @Test
  fun sliceOfTheOtherDirection_keepsTheHeaderInPlace() {
    val slice = mlKitBoxes.filter { it.left < 900 && !it.text.startsWith("S", ignoreCase = true) }
    assertEquals(listOf("Kayaş", null), TimetableParser.parse(slice).map { it.direction })
  }

  @Test
  fun rowByRow_isReadInOrder() = TimetableParser.parse(sheet(kayas, { it / 6 to it % 6 })).assertKayasOnly()

  @Test
  fun shortHours_areNotLost() =
    TimetableParser.parse(sheet(kayas, { it % 25 to it / 25 }) { "${it / 60}:%02d".format(it % 60) }).assertKayasOnly()

  @Test
  fun cutHours_areCompletedAndMarked() {
    assertEquals(Reading("??12"), TimetableParser.readTime(":12"))
    assertEquals(Reading("??24"), TimetableParser.readTime("S:24"))
    val cut = sheet(kayas, { it % 25 to it / 25 }).mapIndexed { i, box -> if (i in 1 until 25) box.copy(text = box.text.drop(2)) else box }
    val result = TimetableParser.parse(cut)
    result.assertKayasOnly()
    assertEquals(24, result.single().times.count { it.certainty == Certainty.Completed })
  }

  @Test
  fun glareOverSeveralRows_doesNotSplitTheDirection() {
    val glare = sheet(kayas, { it % 25 to it / 25 }).filterIndexed { i, _ -> i !in 32..38 }
    val result = TimetableParser.parse(glare).single().times.map { it.minuteOfDay }
    assertEquals("Uydurulmuş saat olmamalı", emptyList<Int>(), result - kayas.toSet())
  }

  @Test
  fun stationByStationTable_isReportedAsConfused() {
    val table = sheet((0 until 30).map { 372 + it / 6 * 9 + it % 6 * 15 }, { it / 6 to it % 6 })
    assertEquals(true, TimetableParser.parse(table).single().confused)
    assertEquals(listOf(false, false), TimetableParser.parse(mlKitBoxes).map { it.confused })
  }
}
