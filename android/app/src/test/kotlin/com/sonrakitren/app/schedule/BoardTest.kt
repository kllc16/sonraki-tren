package com.sonrakitren.app.schedule

import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardTest {
  private val kayas = SampleRoutes[0]
  private val sincan = SampleRoutes[1]

  private fun at(time: String) = parseDepartures(time).single()

  private fun Route.countdownAt(time: String) = boardAt(MONDAY, at(time)) as Board.Countdown

  @Test
  fun sampleRoutes_matchTheSign() {
    assertEquals(73, kayas.weekday!!.size)
    assertEquals(73, sincan.weekday!!.size)
    assertEquals("23:42", formatTime(kayas.weekday!!.last()))
    assertEquals("00:07", formatTime(sincan.weekday!!.last()))
  }

  @Test
  fun countsMinutesToNextTrain() {
    val board = sincan.countdownAt("18:42")
    assertEquals(Departure("18:46", 4), board.next)
    assertEquals(listOf(Departure("18:58", 16), Departure("19:10", 28), Departure("19:22", 40)), board.following)
    assertEquals(Phase.Hurry, board.phase)
  }

  @Test
  fun trainLeavingThisMinute_staysUntilTheMinuteEnds() {
    assertEquals(Departure("18:46", 0), sincan.countdownAt("18:46").next)
    assertEquals(Departure("18:58", 11), sincan.countdownAt("18:47").next)
  }

  @Test
  fun customLimits_changePhase() {
    val limits = ColorLimits(yellowFrom = 20, redFrom = 7)
    assertEquals(
      listOf(Phase.Hurry, Phase.Hurry, Phase.Ready, Phase.Ready, Phase.Relaxed),
      listOf(0, 7, 8, 20, 21).map(limits::phaseFor),
    )
    val route = routeOf("Durak", "Yön", listOf(600, 620))
    assertEquals(Phase.Hurry, (route.boardAt(MONDAY, 593, limits) as Board.Countdown).phase)
    assertEquals(Phase.Ready, (route.boardAt(MONDAY, 593) as Board.Countdown).phase)
  }

  @Test
  fun limits_keepAllThreeColours() {
    assertTrue(ColorLimits.isValid(yellowFrom = 2, redFrom = 1))
    assertTrue(ColorLimits.isValid(yellowFrom = 60, redFrom = 59))
    for ((yellow, red) in listOf(4 to 4, 3 to 5, 10 to 0, 61 to 4)) assertFalse(ColorLimits.isValid(yellow, red))
  }

  @Test
  fun shiftedLimits_stopAtTheEdges() {
    val limits = ColorLimits()
    assertEquals(ColorLimits(yellowFrom = 11, redFrom = 4), limits.shifted(yellowBy = 1))
    assertEquals(ColorLimits(yellowFrom = 10, redFrom = 9), (1..20).fold(limits) { l, _ -> l.shifted(redBy = 1) })
    assertEquals(ColorLimits(yellowFrom = 5, redFrom = 4), (1..20).fold(limits) { l, _ -> l.shifted(yellowBy = -1) })
    assertEquals(ColorLimits(yellowFrom = 10, redFrom = 1), (1..20).fold(limits) { l, _ -> l.shifted(redBy = -1) })
  }

  @Test
  fun phaseLimits() {
    val limits = ColorLimits()
    assertEquals(
      listOf(Phase.Hurry, Phase.Hurry, Phase.Ready, Phase.Ready, Phase.Relaxed, Phase.Relaxed),
      listOf(0, 4, 5, 10, 11, 15).map(limits::phaseFor),
    )
  }

  @Test
  fun lastTrain_crossesMidnight() {
    val beforeMidnight = sincan.countdownAt("23:50")
    assertEquals(Departure("00:07", 17), beforeMidnight.next)
    assertTrue(beforeMidnight.isLastOfDay)
    assertTrue(beforeMidnight.following.isEmpty())

    val afterMidnight = sincan.countdownAt("00:03")
    assertEquals(Departure("00:07", 4), afterMidnight.next)
    assertTrue(afterMidnight.isLastOfDay)
  }

  @Test
  fun followingTrains_stopAtEndOfDay() {
    val board = sincan.countdownAt("23:10")
    assertEquals(listOf("00:07"), board.following.map { it.time })
    assertFalse(board.isLastOfDay)
  }

  @Test
  fun afterLastTrain_showsFirstTrainOfMorning() {
    val board = sincan.boardAt(MONDAY, at("00:08"))
    assertTrue(board is Board.Closed)
    assertEquals(Departure("06:37", 389), board.next)
    assertEquals("06:12", kayas.boardAt(MONDAY, at("23:43")).next.time)
  }

  @Test
  fun firstTrain_countsDownWhenClose() {
    assertTrue(kayas.boardAt(MONDAY, at("05:41")) is Board.Closed)
    assertEquals(Departure("06:12", 30), kayas.countdownAt("05:42").next)
  }

  @Test
  fun everyMinuteOfTheDay_hasABoardAndProgress() {
    for (route in SampleRoutes) for (minute in 0 until MINUTES_PER_DAY) {
      assertTrue(route.boardAt(MONDAY, minute).next.minutesUntil >= 0)
      assertTrue(route.approachAt(MONDAY, minute * 60) in 0f..1f)
    }
  }

  @Test
  fun approach_movesFromPreviousTrainToNext() {
    assertEquals(0.5f, sincan.approachAt(MONDAY, at("18:40") * 60), 0.001f)
    assertEquals(1f, sincan.approachAt(MONDAY, at("18:46") * 60), 0.001f)
  }

  /** Hafta içi 06:00, 12:00 ve 00:10; hafta sonu 08:00, 14:00 ve 00:40. */
  private val split = routeOf("Durak", "Yön", weekday = listOf(360, 720, 10), weekend = listOf(480, 840, 40))

  private fun DayOfWeek.nextAt(time: String) = split.boardAt(this, at(time)).let { it.next.time to it.table }

  @Test
  fun weekendTable_isUsedOnWeekends() {
    assertEquals("12:00" to Days.Weekday, FRIDAY.nextAt("11:50"))
    assertEquals("14:00" to Days.Weekend, SATURDAY.nextAt("11:50"))
    assertEquals("14:00" to Days.Weekend, SUNDAY.nextAt("11:50"))
    assertEquals(Days.All, sincan.boardAt(SATURDAY, 700).table)
  }

  @Test
  fun trainsAfterMidnight_belongToTheEveningBefore() {
    assertEquals("00:10" to Days.Weekday, FRIDAY.nextAt("23:50"))
    // Cumartesi 00:05'te hâlâ cumanın son treni beklenir, sonra hafta sonu tablosuna geçilir.
    assertEquals("00:10" to Days.Weekday, SATURDAY.nextAt("00:05"))
    assertEquals("08:00" to Days.Weekend, SATURDAY.nextAt("00:11"))
    // Pazartesi 00:11'de pazarın son treni daha kalkmadı.
    assertEquals("00:40" to Days.Weekend, MONDAY.nextAt("00:11"))
    assertEquals("06:00" to Days.Weekday, MONDAY.nextAt("00:41"))
  }

  @Test
  fun missingTable_fallsBackToTheOther() {
    val weekdayOnly = routeOf("Durak", "Yön", weekday = listOf(600), weekend = emptyList())
    assertEquals(Days.Weekday, weekdayOnly.boardAt(SUNDAY, 590).table)
    val weekendOnly = routeOf("Durak", "Yön", weekday = emptyList(), weekend = listOf(600))
    assertEquals(Days.Weekend, weekendOnly.boardAt(MONDAY, 590).table)
  }

  @Test
  fun everyMinuteOfTheWeek_hasABoardAndProgress() {
    for (day in DayOfWeek.entries) for (minute in 0 until MINUTES_PER_DAY) {
      assertTrue(split.boardAt(day, minute).next.minutesUntil >= 0)
      assertTrue(split.approachAt(day, minute * 60) in 0f..1f)
    }
  }
}
