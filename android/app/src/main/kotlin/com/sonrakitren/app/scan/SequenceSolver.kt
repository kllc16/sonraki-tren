package com.sonrakitren.app.scan

import com.sonrakitren.app.schedule.MINUTES_PER_DAY

/** Tarifede sırayla gelen parçalar. */
sealed interface SequenceItem

/** Burada bir sefer hiç görülmemiş olabilir, örneğin fotoğrafın kestiği sütun sonu. */
data class PossibleGap(val cost: Double) : SequenceItem

/** Tabeladan okunan tek bir saat. [digits] dört hanedir, okunamayan hane '?' olur: 17:5? için "175?". */
data class Reading(val digits: String) : SequenceItem {
  init {
    require(digits.length == 4 && digits.all { it.isDigit() || it == '?' }) { "Geçersiz okuma: $digits" }
  }

  val isComplete
    get() = '?' !in digits

  companion object {
    val Missing = Reading("????")
  }
}

enum class Certainty {
  /** Tabeladan okunduğu gibi. */
  Read,
  /** Eksik haneleri ya da tamamı sefer aralığından bulundu. */
  Completed,
  /** Okunan değer sefer düzenine uymadığı için değiştirildi. */
  Corrected,
}

/** [minuteOfDay] 0-1439 arasıdır. */
data class SolvedTime(val minuteOfDay: Int, val certainty: Certainty)

/**
 * Eksik ve yanlış okunan saatleri sefer aralığından bulur.
 *
 * Tarifelerde aralık seyrek değişir (12, 12, 12, 15, 15...). Aralığın en az değiştiği diziyi arar;
 * okunan bir haneyi değiştirmek de bedellidir, bu yüzden sağlam okumalara ancak düzeni açıkça bozarlarsa dokunur.
 */
object SequenceSolver {
  private const val HEADWAY_CHANGE = 1.0
  private const val MISREAD_DIGIT = 1.5
  private const val LONG_GAP = 1.0
  private const val ODD_HEADWAY = 0.05
  private const val LONG_GAP_MINUTES = 90
  private const val MAX_GAP_MINUTES = 12 * 60

  private class Node(val time: SolvedTime, val headway: Int, val cost: Double, val previous: Node?)

  fun solve(items: List<SequenceItem>): List<SolvedTime> {
    val readings = items.filterIsInstance<Reading>()
    if (readings.isEmpty()) return emptyList()
    // Hiç görülmeyen satır için her dakikayı denemek hem çok yavaş hem anlamsız: tarifede geçen aralıklar yeter.
    val usual = readings.zipWithNext().mapNotNull { (a, b) -> headwayBetween(a, b) }.toSet()
    var layer = emptyList<Node>()
    for (item in items) {
      val next =
        when (item) {
          is PossibleGap -> layer + layer.mapNotNull { it.oneMoreTrain(item.cost) }
          is Reading ->
            if (layer.isEmpty()) candidates(item).map { (minute, cost) -> Node(item.solvedAs(minute), 0, cost, null) }
            else if (item == Reading.Missing) layer.flatMap { it.unseenTrain(usual) }.cheapest()
            else extend(layer, item)
        }
      // Hiçbir düzen kurulamıyorsa okunanı olduğu gibi bırakmak, uydurmaktan iyidir.
      if (next.isEmpty() && item is Reading) return readings.filter { it.isComplete }.mapNotNull(::asRead)
      layer = next
    }
    return generateSequence(layer.minBy { it.cost }) { it.previous }.map { it.time }.toList().asReversed()
  }

  private fun extend(layer: List<Node>, reading: Reading): List<Node> {
    val options = candidates(reading)
    val best = HashMap<Int, Node>()
    for (from in layer) for ((minute, readCost) in options) {
      val headway = Math.floorMod(minute - from.time.minuteOfDay, MINUTES_PER_DAY)
      if (headway == 0 || headway > MAX_GAP_MINUTES) continue
      var cost = from.cost + readCost
      if (from.headway != 0 && from.headway != headway) cost += HEADWAY_CHANGE
      if (headway > LONG_GAP_MINUTES) cost += LONG_GAP
      // Son hanesi kesik saatlerde 30 ve 31 dakika aynı görünür; tarifeler yuvarlak olanı kullanır.
      if (headway > 20 && headway % 5 != 0) cost += ODD_HEADWAY
      val key = minute * MINUTES_PER_DAY + headway
      val known = best[key]
      if (known == null || cost < known.cost) best[key] = Node(reading.solvedAs(minute), headway, cost, from)
    }
    return best.values.toList()
  }

  private fun headwayBetween(a: Reading, b: Reading): Int? {
    if (!a.isComplete || !b.isComplete) return null
    val from = minuteOf(a.digits) ?: return null
    val to = minuteOf(b.digits) ?: return null
    return Math.floorMod(to - from, MINUTES_PER_DAY).takeIf { it in 1..LONG_GAP_MINUTES }
  }

  private fun Node.unseenTrain(usual: Set<Int>): List<Node> =
    (if (headway == 0) usual else usual + headway).map { next ->
      val change = if (headway != 0 && headway != next) HEADWAY_CHANGE else 0.0
      Node(SolvedTime((time.minuteOfDay + next) % MINUTES_PER_DAY, Certainty.Completed), next, cost + change, this)
    }

  private fun List<Node>.cheapest() = groupBy { it.time.minuteOfDay * MINUTES_PER_DAY + it.headway }.values.map { same -> same.minBy { it.cost } }

  /** Aynı aralıkla bir tren daha: görülmeyen sefer ancak düzeni sürdürüyorsa eklenir. */
  private fun Node.oneMoreTrain(extraCost: Double): Node? {
    if (headway == 0) return null
    val minute = (time.minuteOfDay + headway) % MINUTES_PER_DAY
    return Node(SolvedTime(minute, Certainty.Completed), headway, cost + extraCost, this)
  }

  private fun Reading.solvedAs(minute: Int) =
    SolvedTime(
      minute,
      when {
        !isComplete -> Certainty.Completed
        minuteOf(digits) == minute -> Certainty.Read
        else -> Certainty.Corrected
      },
    )

  private fun asRead(reading: Reading) = minuteOf(reading.digits)?.let { SolvedTime(it, Certainty.Read) }

  /** Okumaya uyan dakikalar bedelsiz, tek hanesi farklı olanlar bedelli. */
  private fun candidates(reading: Reading): List<Pair<Int, Double>> =
    (0 until MINUTES_PER_DAY).mapNotNull { minute ->
      val digits = digitsOf(minute)
      val wrong = digits.indices.count { reading.digits[it] != '?' && reading.digits[it] != digits[it] }
      when (wrong) {
        0 -> minute to 0.0
        1 -> minute to MISREAD_DIGIT
        else -> null
      }
    }

  private fun digitsOf(minute: Int) = "%02d%02d".format(java.util.Locale.ROOT, minute / 60, minute % 60)

  private fun minuteOf(digits: String): Int? {
    val hour = digits.take(2).toInt()
    val minute = digits.drop(2).toInt()
    return if (hour < 24 && minute < 60) hour * 60 + minute else null
  }
}
