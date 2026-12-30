package com.sonrakitren.app.schedule

import android.content.Context
import androidx.core.content.edit

private const val YELLOW_FROM = "yellow_from"
private const val RED_FROM = "red_from"

/** Kullanıcının seçtiği renk sınırları. */
class LimitsStore(context: Context) {
  private val settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

  fun load(): ColorLimits {
    val default = ColorLimits()
    val yellowFrom = settings.getInt(YELLOW_FROM, default.yellowFrom)
    val redFrom = settings.getInt(RED_FROM, default.redFrom)
    return if (ColorLimits.isValid(yellowFrom, redFrom)) ColorLimits(yellowFrom, redFrom) else default
  }

  fun save(limits: ColorLimits) =
    settings.edit {
      putInt(YELLOW_FROM, limits.yellowFrom)
      putInt(RED_FROM, limits.redFrom)
    }
}
