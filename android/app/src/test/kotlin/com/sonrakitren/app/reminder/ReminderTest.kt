package com.sonrakitren.app.reminder

import com.sonrakitren.app.schedule.SampleRoutes
import com.sonrakitren.app.schedule.formatTime
import java.time.LocalDateTime
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class ReminderTest {
  private val route = SampleRoutes[1]

  /** Cuma gününün [index]'inci treni. */
  private fun train(index: Int): LocalDateTime {
    val friday = LocalDateTime.parse("2026-12-25T00:00")
    return friday.plusMinutes(route.departuresOn(friday.dayOfWeek)[index].toLong())
  }

  private fun check(now: LocalDateTime, vararg trains: LocalDateTime, lead: Int = 10) =
    checkReminders(trains.map { Reminder(route.id, it) }.toSet(), SampleRoutes, now, lead)

  @Test
  fun waitsThenFiresExactlyAtLead() {
    val train = train(20)
    val early = check(train.minusMinutes(11).plusSeconds(59), train)
    assertTrue(early.due.isEmpty())
    assertEquals(train.minusMinutes(10), early.nextAlarm)

    val onTime = check(train.minusMinutes(10), train)
    assertEquals(10, onTime.due.single().minutesLeft)
    assertTrue(onTime.waiting.isEmpty())
    assertNull(onTime.nextAlarm)
  }

  @Test
  fun lateAlarmTellsTheRealMinutes() = assertEquals(3, check(train(20).minusMinutes(3), train(20)).due.single().minutesLeft)

  @Test
  fun departedTrainIsDropped() {
    val result = check(train(20), train(20))
    assertTrue(result.due.isEmpty() && result.waiting.isEmpty() && result.nextAlarm == null)
  }

  @Test
  fun lastTrainAfterMidnight() {
    val last = train(route.departuresOn(train(0).dayOfWeek).lastIndex)
    assertEquals("00:07", formatTime(last.hour * 60 + last.minute))
    val now = last.minusMinutes(20)
    assertEquals(last.minusMinutes(10), check(now, last).nextAlarm)
    assertEquals(1, check(last.minusMinutes(9), last).due.size)
  }

  @Test
  fun removedRouteOrTimeIsDropped() {
    val now = train(20).minusMinutes(30)
    assertTrue(check(now, train(20).plusMinutes(1)).waiting.isEmpty())
    assertTrue(checkReminders(setOf(Reminder("yok", train(20))), SampleRoutes, now, 10).waiting.isEmpty())
  }

  @Test
  fun earliestAlarmComesFirst() {
    val result = check(train(20).minusMinutes(60), train(22), train(20), train(21))
    assertEquals(3, result.waiting.size)
    assertEquals(train(20).minusMinutes(10), result.nextAlarm)
  }

  @Test
  fun survivesSaving() {
    val reminder = Reminder("Hava durağı|Sincan yönü", train(20))
    assertEquals(reminder, Reminder.decode(reminder.encode()))
    assertNull(Reminder.decode("bozuk"))
    assertNull(Reminder.decode(""))
  }
}
