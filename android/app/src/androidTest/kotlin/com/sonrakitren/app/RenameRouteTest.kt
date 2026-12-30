package com.sonrakitren.app

import android.app.Application
import androidx.test.platform.app.InstrumentationRegistry
import com.sonrakitren.app.reminder.Reminder
import com.sonrakitren.app.schedule.Days
import com.sonrakitren.app.schedule.Route
import com.sonrakitren.app.schedule.stationKey
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Uygulamanın gerçek kayıtlarına yazar, eklediği yönü sonunda siler. */
class RenameRouteTest {
  @Test
  fun bellAndWalkFollowTheNewName() =
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      val model = AppViewModel(InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application)
      val times = listOf(600, 615)
      val old = Route("deneme|kuzey", "Deneme", "Kuzey", times, times)
      val new = old.copy(id = "yeni deneme|kuzey", station = "Yeni Deneme")
      model.saveScan(listOf(old), Days.All)
      val departure = LocalDate.now().plusDays(1).atTime(10, 15)
      model.addReminder(Reminder(old.id, departure))
      model.shiftWalk(old.stationKey, 7)

      model.replace(old, new)
      assertEquals(7, model.state.value.walks[new.stationKey])
      assertEquals(listOf(departure), model.state.value.reminders.filter { it.routeId == new.id }.map { it.departure })

      model.delete(new)
      assertFalse(model.state.value.reminders.any { it.routeId == new.id })
      model.shiftWalk(old.stationKey, -7)
      model.shiftWalk(new.stationKey, -7)
    }
}
