package com.sonrakitren.app.reminder

import android.content.Context
import androidx.core.content.edit

const val DEFAULT_LEAD = 10
val LeadRange = 1..60

private const val LEAD = "reminder_lead"
private const val REMINDERS = "reminders"

/** Kurulu hatırlatmalar ve trenden kaç dakika önce haber verileceği. */
class ReminderStore(context: Context) {
  private val reminders = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
  private val settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

  fun load(): Set<Reminder> = reminders.getStringSet(REMINDERS, null).orEmpty().mapNotNull(Reminder::decode).toSet()

  fun save(new: Set<Reminder>) = reminders.edit { putStringSet(REMINDERS, new.map { it.encode() }.toSet()) }

  var lead: Int
    get() = settings.getInt(LEAD, DEFAULT_LEAD).coerceIn(LeadRange)
    set(value) = settings.edit { putInt(LEAD, value.coerceIn(LeadRange)) }
}
