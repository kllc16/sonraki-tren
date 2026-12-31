package com.sonrakitren.app.schedule

import android.content.Context
import androidx.core.content.edit

/** Her yönde inilen durak; varış saati ona göre gösterilir. */
class DestinationStore(context: Context) {
  private val saved = context.getSharedPreferences("destinations", Context.MODE_PRIVATE)

  /** [Route.id] ile durak adı. */
  fun load(): Map<String, String> = saved.all.mapNotNull { (id, station) -> (station as? String)?.let { id to it } }.toMap()

  /** [station] null ise seçim kaldırılır. */
  fun save(routeId: String, station: String?) = saved.edit { if (station == null) remove(routeId) else putString(routeId, station) }
}
