package com.sonrakitren.app.schedule

import java.time.DayOfWeek

/** Renk sınırları: kalan süre [yellowFrom] dakikaya inince sarı, [redFrom] dakikaya inince kırmızı; öncesi yeşil. */
data class ColorLimits(val yellowFrom: Int = 10, val redFrom: Int = 4) {
  init {
    require(isValid(yellowFrom, redFrom)) { "Geçersiz renk sınırı: sarı $yellowFrom, kırmızı $redFrom" }
  }

  fun phaseFor(minutes: Int): Phase =
    when {
      minutes <= redFrom -> Phase.Hurry
      minutes <= yellowFrom -> Phase.Ready
      else -> Phase.Relaxed
    }

  /** Sınırları dakika dakika kaydırır; sonuç geçersizse olduğu gibi kalır. */
  fun shifted(yellowBy: Int = 0, redBy: Int = 0): ColorLimits =
    if (isValid(yellowFrom + yellowBy, redFrom + redBy)) ColorLimits(yellowFrom + yellowBy, redFrom + redBy) else this

  companion object {
    const val MAX_MINUTES = 60

    /** Kırmızı en az 1 dakika sürer ve sarıdan sonra gelir; böylece üç renk de görünür. */
    fun isValid(yellowFrom: Int, redFrom: Int) = redFrom >= 1 && yellowFrom > redFrom && yellowFrom <= MAX_MINUTES
  }
}

enum class Phase { Relaxed, Ready, Hurry }

data class Departure(val time: String, val minutesUntil: Int)

/** Bir yön ekranında belli bir dakikada gösterilecek her şey. */
sealed interface Board {
  val next: Departure
  val following: List<Departure>

  /** [next] treninin alındığı tablo. */
  val table: Days

  data class Countdown(
    override val next: Departure,
    override val following: List<Departure>,
    override val table: Days,
    val phase: Phase,
    val isLastOfDay: Boolean,
  ) : Board

  /** Gece seferler bittiğinde: [next] bir sonraki sefer gününün ilk trenidir. */
  data class Closed(
    override val next: Departure,
    override val following: List<Departure>,
    override val table: Days,
  ) : Board
}

/** İlk trene bundan uzun süre varsa geri sayım yerine "seferler bitti" ekranı gösterilir. */
const val CLOSED_WAIT_MINUTES = 30

fun Route.boardAt(day: DayOfWeek, minuteOfDay: Int, limits: ColorLimits = ColorLimits()): Board {
  val upcoming = upcomingFrom(day, minuteOfDay).take(4).toList()
  val first = upcoming.first()
  val following = upcoming.drop(1).map { it.departure }
  return if (first.isFirstOfDay && first.departure.minutesUntil > CLOSED_WAIT_MINUTES) {
    Board.Closed(first.departure, following, first.table)
  } else {
    Board.Countdown(
      next = first.departure,
      // Günün son treninden sonra ertesi sabahın trenlerini "sonraki" diye göstermek yanıltıcı olur.
      following = if (first.isLastOfDay) emptyList() else upcoming.drop(1).takeWhile { !it.isFirstOfDay }.map { it.departure },
      table = first.table,
      phase = limits.phaseFor(first.departure.minutesUntil),
      isLastOfDay = first.isLastOfDay,
    )
  }
}

/** Önceki trenden sonrakine kadar geçen yolun oranı: 0 önceki tren yeni kalktı, 1 sonraki tren durakta. */
fun Route.approachAt(day: DayOfWeek, secondOfDay: Int): Float {
  val minute = secondOfDay / 60
  val next = minute + upcomingFrom(day, minute).first().departure.minutesUntil
  val previous =
    (-1..1).maxOf { offset ->
      val shift = offset * MINUTES_PER_DAY
      departuresOn(day + offset.toLong()).lastOrNull { it + shift < next }?.plus(shift) ?: Int.MIN_VALUE
    }
  val headway = (next - previous).coerceAtMost(30) * 60f
  return (1f - (next * 60 - secondOfDay) / headway).coerceIn(0f, 1f)
}

private class Upcoming(val departure: Departure, val table: Days, val isFirstOfDay: Boolean, val isLastOfDay: Boolean)

/** Dünün gece yarısını geçen seferlerinden başlayıp bugün ve yarına uzanır. */
private fun Route.upcomingFrom(day: DayOfWeek, minuteOfDay: Int): Sequence<Upcoming> =
  (-1..1).asSequence().flatMap { offset ->
    val serviceDay = day + offset.toLong()
    val departures = departuresOn(serviceDay)
    val table = tableOn(serviceDay)
    // Bu hesap sık yapılır; geçmiş seferlerin saati boşuna yazıya çevrilmez.
    val from = departures.binarySearch(minuteOfDay - offset * MINUTES_PER_DAY).let { if (it < 0) -it - 1 else it }
    (from..departures.lastIndex).asSequence().map { index ->
      Upcoming(
        departure = Departure(formatTime(departures[index]), departures[index] + offset * MINUTES_PER_DAY - minuteOfDay),
        table = table,
        isFirstOfDay = index == 0,
        isLastOfDay = index == departures.lastIndex,
      )
    }
  }
