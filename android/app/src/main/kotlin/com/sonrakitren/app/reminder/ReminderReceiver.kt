package com.sonrakitren.app.reminder

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.sonrakitren.app.MainActivity
import com.sonrakitren.app.R
import com.sonrakitren.app.schedule.formatTime
import com.sonrakitren.app.schedule.savedRoutes
import com.sonrakitren.app.ui.SignColors
import java.time.LocalDateTime
import java.time.ZoneId

private const val CHANNEL = "tren"

/** Alarm geldiğinde haber verir. Yeniden başlatma, güncelleme ve saat değişikliğinden sonra alarmı yeniden kurar. */
class ReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) = syncReminders(context)
}

/** Vakti gelenleri bildirir, geçersizleri siler ve sıradaki için tek bir alarm kurar. Ne zaman çağrılsa doğru sonuca varır. */
fun syncReminders(context: Context) {
  val store = ReminderStore(context)
  val saved = store.load()
  val check = checkReminders(saved, savedRoutes(context), LocalDateTime.now(), store.lead)
  // Önce kaydet: aynı haber iki kez verilmesin.
  if (check.waiting != saved) store.save(check.waiting)
  check.due.forEach { notify(context, it) }
  schedule(context, check.nextAlarm)
}

private fun schedule(context: Context, time: LocalDateTime?) {
  val alarms = context.getSystemService(AlarmManager::class.java)
  val alarm = PendingIntent.getBroadcast(context, 0, Intent(context, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
  if (time == null) return alarms.cancel(alarm)
  val millis = time.toMillis()
  // Widget'tan farklı olarak telefonu uyandırır: haber, ekran kapalıyken de vaktinde gelmeli.
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
    alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, alarm)
  } else {
    alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, alarm)
  }
}

private fun LocalDateTime.toMillis() = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

@SuppressLint("MissingPermission") // İzin yoksa sistem bildirimi sessizce atar; zil kurulurken izin zaten istenir.
private fun notify(context: Context, due: DueReminder) {
  val departure = due.reminder.departure
  val time = formatTime(departure.hour * 60 + departure.minute)
  val notifications = NotificationManagerCompat.from(context)
  notifications.createNotificationChannel(
    NotificationChannel(CHANNEL, "Tren hatırlatmaları", NotificationManager.IMPORTANCE_HIGH)
  )
  notifications.notify(
    due.reminder.encode(),
    0,
    NotificationCompat.Builder(context, CHANNEL)
      .setSmallIcon(R.drawable.ic_notification)
      .setColor(SignColors.Navy.toArgb())
      .setContentTitle("Trene ${due.minutesLeft} dk kaldı")
      .setContentText("$time, ${due.route.station}, ${due.route.direction} yönü")
      .setContentIntent(MainActivity.open(context, due.route.id))
      .setCategory(NotificationCompat.CATEGORY_REMINDER)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setAutoCancel(true)
      // Tren kalktıktan sonra bildirimin anlamı kalmaz.
      .setTimeoutAfter(departure.plusMinutes(1).toMillis() - System.currentTimeMillis())
      .build(),
  )
}
