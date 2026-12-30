package com.sonrakitren.app.schedule

import android.content.Context
import androidx.core.content.edit

/** Durağa yürüme süresi, dakika. 0: girilmemiş, genel renk sınırları geçerli. */
val WalkRange = 0..30

/** Evden çıkmak için sarıda kalınan süre. */
private const val LEAVING_MINUTES = 5

/** Aynı duraktaki iki yön aynı süreyi paylaşır. */
val Route.stationKey: String
  get() = id.substringBefore('|')

/** Yürüme süresi girilmişse kırmızı "yürüyerek yetişemezsin", sarı "çıkma vakti" demektir. */
fun ColorLimits.forWalk(minutes: Int?): ColorLimits =
  if (minutes == null || minutes !in WalkRange || minutes == 0) this else ColorLimits(yellowFrom = minutes + LEAVING_MINUTES, redFrom = minutes)

class WalkStore(context: Context) {
  private val saved = context.getSharedPreferences("walk", Context.MODE_PRIVATE)

  /** [Route.stationKey] ile dakika. */
  fun load(): Map<String, Int> = saved.all.mapNotNull { (key, value) -> (value as? Int)?.let { key to it } }.toMap()

  fun save(station: String, minutes: Int) =
    saved.edit { if (minutes == 0) remove(station) else putInt(station, minutes.coerceIn(WalkRange)) }
}
