package com.sonrakitren.app.widget

import com.sonrakitren.app.schedule.SampleRoutes
import com.sonrakitren.app.schedule.boardAt
import com.sonrakitren.app.schedule.parseDepartures
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetContentTest {
  private val kayas = SampleRoutes[0]
  private val sincan = SampleRoutes[1]

  private fun at(time: String) = parseDepartures(time).single() % 1440

  private fun sincanAt(time: String) = sincan.boardAt(MONDAY, at(time)).cardText()

  @Test
  fun card_showsMinutesAndTrain() {
    assertEquals(CardText("4", " dk!", "18:46 treni", "Sonra 18:58, 19:10", "4 dakika kaldı, 18:46 treni"), sincanAt("18:42"))
    assertEquals(" dk", sincanAt("18:47").unit)
    assertEquals("Şimdi", sincanAt("18:46").big)
    assertEquals("", sincanAt("18:46").unit)
  }

  @Test
  fun lastTrainAndNight_areNamed() {
    val last = sincanAt("00:05")
    assertEquals("00:07, son tren", last.caption)
    assertEquals("", last.following)
    assertEquals(CardText("06:37", "", "ilk tren", "", "Seferler bitti, ilk tren 06:37"), sincanAt("01:00"))
  }

  @Test
  fun refresh_isEveryMinuteWhileCounting() {
    assertEquals(1, minutesUntilChange(listOf(kayas.boardAt(MONDAY, at("12:00")))))
    // Biri bitmiş, öteki hâlâ sayıyor.
    assertEquals(1, minutesUntilChange(listOf(kayas, sincan).map { it.boardAt(MONDAY, at("23:50")) }))
    assertNull(minutesUntilChange(emptyList()))
  }

  /** Alarm beklenirken widget'ta görünen hiçbir şey değişmemeli; geldiğinde ise mutlaka ileri gitmeli. */
  @Test
  fun refresh_neverMissesAChange() {
    fun boardsAt(day: DayOfWeek, minute: Int) =
      listOf(kayas, sincan).map { it.boardAt(day + (minute / 1440).toLong(), minute % 1440) }

    for (day in DayOfWeek.entries) for (minute in 0 until 1440) {
      val now = boardsAt(day, minute)
      val next = boardsAt(day, minute + 1)
      val wait = minutesUntilChange(now)!!
      assertTrue("$day $minute: $wait", wait >= 1)
      if (wait > 1) {
        // Bekleme her dakika bir azalıyor ve yazılar aynı kalıyorsa, alarm gelene kadar hiçbir değişiklik kaçmaz.
        assertEquals("$day $minute", now.map { it.cardText() }, next.map { it.cardText() })
        assertEquals("$day $minute", wait - 1, minutesUntilChange(next))
      }
    }
  }

  @Test
  fun grid_fitsTheSize() {
    assertEquals(WidgetGrid(2, 1), widgetGrid(350, 200, routeCount = 2))
    assertEquals(WidgetGrid(1, 1), widgetGrid(160, 160, routeCount = 2))
    assertEquals(WidgetGrid(1, 2), widgetGrid(160, 330, routeCount = 2))
    assertEquals(WidgetGrid(2, 2), widgetGrid(350, 330, routeCount = 9))
    assertEquals(WidgetGrid(1, 1), widgetGrid(350, 330, routeCount = 1))
    assertEquals(WidgetGrid(1, 1), widgetGrid(0, 0, routeCount = 0))
  }
}
