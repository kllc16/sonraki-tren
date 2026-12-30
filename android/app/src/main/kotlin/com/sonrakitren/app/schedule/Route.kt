package com.sonrakitren.app.schedule

import java.time.DayOfWeek

const val MINUTES_PER_DAY = 24 * 60

/** Bir tablonun geçerli olduğu günler. */
enum class Days { All, Weekday, Weekend }

/**
 * Bir duraktan tek yöne giden trenler.
 *
 * Kalkışlar, sefer gününün gece yarısından itibaren dakika cinsindendir ve artan sıradadır.
 * Gece yarısını geçen seferler 1440'tan büyüktür: 00:07 treni önceki günün son seferi olarak 1447'dir.
 *
 * Her gün aynı saatler geçerliyse iki tablo eşittir. Henüz eklenmemiş tablo null'dır, onun yerine diğeri gösterilir.
 */
data class Route(
  val id: String,
  val station: String,
  val direction: String,
  val weekday: List<Int>?,
  val weekend: List<Int>?,
) {
  init {
    require(weekday != null || weekend != null) { "$id: en az bir tablo gerekli" }
    for (departures in listOfNotNull(weekday, weekend)) {
      require(departures.isNotEmpty()) { "$id: en az bir sefer gerekli" }
      require(departures.zipWithNext().all { (a, b) -> a < b }) { "$id: seferler artan sırada olmalı" }
    }
  }

  /** O gün hangi tablonun gösterildiği. */
  fun tableOn(day: DayOfWeek): Days {
    val isWeekend = day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY
    return when {
      weekday == weekend -> Days.All
      weekday == null || (isWeekend && weekend != null) -> Days.Weekend
      else -> Days.Weekday
    }
  }

  fun departuresOn(day: DayOfWeek): List<Int> = checkNotNull(if (tableOn(day) == Days.Weekend) weekend else weekday)
}

/** "23:37", "00:07" gibi tabela sırasındaki saatleri, gece yarısı geçişini hesaba katarak çevirir. */
fun parseDepartures(times: String): List<Int> {
  var dayOffset = 0
  var previous = -1
  return times.trim().split(Regex("\\s+")).map { text ->
    val (hour, minute) = text.split(":").map(String::toInt)
    require(hour in 0..23 && minute in 0..59) { "Geçersiz saat: $text" }
    val ofDay = hour * 60 + minute
    if (ofDay + dayOffset < previous) dayOffset += MINUTES_PER_DAY
    (ofDay + dayOffset).also { previous = it }
  }
}

fun formatTime(minutes: Int): String {
  val ofDay = Math.floorMod(minutes, MINUTES_PER_DAY)
  val hour = ofDay / 60
  val minute = ofDay % 60
  return buildString(5) {
    append('0' + hour / 10).append('0' + hour % 10).append(':')
    append('0' + minute / 10).append('0' + minute % 10)
  }
}
