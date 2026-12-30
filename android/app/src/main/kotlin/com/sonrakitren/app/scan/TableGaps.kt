package com.sonrakitren.app.scan

/** Tabelanın bir kısmı fotoğrafta olmayabilir. Kırpılmış bir tabela tamamı gibi kaydedilirse "son tren" yanlış olur. */
data class TableGaps(
  /** İlk tren gün ortasına kalmışsa. */
  val lateStart: Int? = null,
  /** Gün ortasında, komşularından çok daha uzun bir boşluk. */
  val hole: Pair<Int, Int>? = null,
  /** Son tren akşamdan önce bitiyorsa. */
  val earlyEnd: Int? = null,
) {
  val any
    get() = lateStart != null || hole != null || earlyEnd != null
}

private const val STARTS_BY = 8 * 60
private const val ENDS_AFTER = 21 * 60
private const val HOLE_MINUTES = 40
private const val HOLE_RATIO = 3.5

/** [departures] sefer günü sırasındadır (gece yarısından sonrası 1440'tan büyük). */
fun gapsIn(departures: List<Int>): TableGaps {
  if (departures.isEmpty()) return TableGaps()
  val headways = departures.zipWithNext { a, b -> b - a }
  val hole =
    headways.indices
      .filter { i ->
        val beside = maxOf(headways.getOrElse(i - 1) { 0 }, headways.getOrElse(i + 1) { 0 })
        beside > 0 && headways[i] >= HOLE_MINUTES && headways[i] > beside * HOLE_RATIO
      }
      .maxByOrNull { headways[it] }
  return TableGaps(
    lateStart = departures.first().takeIf { it > STARTS_BY },
    hole = hole?.let { departures[it] to departures[it + 1] },
    earlyEnd = departures.last().takeIf { it < ENDS_AFTER },
  )
}
