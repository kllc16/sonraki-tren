package com.sonrakitren.app.reminder

import com.sonrakitren.app.schedule.MINUTES_PER_DAY
import com.sonrakitren.app.schedule.Route
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Kullanıcının haber istediği tek bir tren. */
data class Reminder(val routeId: String, val departure: LocalDateTime) {
  fun encode() = "$departure $routeId"

  companion object {
    /** Bozuk kayıtta null. */
    fun decode(text: String): Reminder? =
      runCatching { Reminder(text.substringAfter(' '), LocalDateTime.parse(text.substringBefore(' '))) }.getOrNull()
  }
}

class DueReminder(val reminder: Reminder, val route: Route, val minutesLeft: Int)

/** [due] şimdi haber verilecek, [waiting] sırasını bekliyor; geri kalanı artık geçersiz. */
class ReminderCheck(val due: List<DueReminder>, val waiting: Set<Reminder>, val nextAlarm: LocalDateTime?)

/** Trenden [lead] dakika önce haber verilir. Kalkmış ya da tarifeden çıkmış trenin hatırlatması düşer. */
fun checkReminders(reminders: Set<Reminder>, routes: List<Route>, now: LocalDateTime, lead: Int): ReminderCheck {
  val minute = now.truncatedTo(ChronoUnit.MINUTES)
  val due = ArrayList<DueReminder>()
  val waiting = LinkedHashSet<Reminder>()
  for (reminder in reminders.sortedBy { it.departure }) {
    val route = routes.find { it.id == reminder.routeId } ?: continue
    val minutesLeft = ChronoUnit.MINUTES.between(minute, reminder.departure).toInt()
    when {
      minutesLeft <= 0 || !route.hasTrainAt(reminder.departure) -> Unit
      minutesLeft <= lead -> due += DueReminder(reminder, route, minutesLeft)
      else -> waiting += reminder
    }
  }
  return ReminderCheck(due, waiting, waiting.firstOrNull()?.departure?.minusMinutes(lead.toLong()))
}

/** Gece yarısından sonraki trenler bir önceki günün tablosunda da durabilir. */
private fun Route.hasTrainAt(time: LocalDateTime): Boolean {
  val minute = time.hour * 60 + time.minute
  return minute in departuresOn(time.dayOfWeek) || minute + MINUTES_PER_DAY in departuresOn(time.dayOfWeek - 1)
}
