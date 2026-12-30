package com.sonrakitren.app.schedule

import android.content.Context
import androidx.core.content.edit
import kotlin.random.Random

/** Durakların birbirinden ayrıldığı renk sayısı; renklerin kendisi ekran tarafındadır. */
const val STATION_COLORS = 8

/**
 * Her durağa bir renk sırası verir. Yeni durak rastgele bir renk alır, sonra hep onda kalır.
 * Renkler bitmeden iki durak aynı renge düşmez.
 */
fun colorsFor(stations: Collection<String>, saved: Map<String, Int>, random: Random = Random): Map<String, Int> {
  val used = IntArray(STATION_COLORS)
  val result = LinkedHashMap<String, Int>()
  val waiting = mutableListOf<String>()
  for (station in stations.distinct()) {
    val color = saved[station]?.takeIf { it in 0 until STATION_COLORS && used[it] == 0 }
    if (color == null) waiting += station
    else {
      result[station] = color
      used[color]++
    }
  }
  for (station in waiting) {
    val least = used.min()
    // Renkler tükendiyse durağın eski rengi, yine de en az kullanılanlardansa korunur.
    val color = saved[station]?.takeIf { it in 0 until STATION_COLORS && used[it] == least } ?: used.indices.filter { used[it] == least }.random(random)
    result[station] = color
    used[color]++
  }
  return result
}

class StationColorStore(context: Context) {
  private val saved = context.getSharedPreferences("station_colors", Context.MODE_PRIVATE)

  /** [Route.stationKey] ile renk sırası; rengi olmayan durağa verip kaydeder. */
  fun colorsFor(routes: List<Route>): Map<String, Int> {
    val before = saved.all.mapNotNull { (key, value) -> (value as? Int)?.let { key to it } }.toMap()
    val colors = colorsFor(routes.map { it.stationKey }, before)
    if (colors.any { (station, color) -> before[station] != color }) saved.edit { colors.forEach { (station, color) -> putInt(station, color) } }
    return colors
  }

  /** Durağın adı düzeltilince rengi değişmesin. */
  fun rename(old: String, new: String) {
    if (old != new && new !in saved && old in saved) saved.edit { putInt(new, saved.getInt(old, 0)) }
  }
}
