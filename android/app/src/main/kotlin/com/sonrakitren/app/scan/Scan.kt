package com.sonrakitren.app.scan

import com.sonrakitren.app.schedule.Days

/** Fotoğraftaki bir tablo. Hafta içi ve hafta sonu ayrı yazılmışsa her biri ayrı tablodur. */
data class ScannedTable(
  val directions: List<ScannedDirection>,
  val days: Days = Days.All,
  /** Saate benzemediği için alınamayan yazı sayısı. */
  val skipped: Int = 0,
)

enum class ScanProblem {
  NoTimes,
  Unreadable,
  /** PDF açılamadı ya da içindeki tablo tanınmadı. */
  BadPdf,
  /** Gemini anahtarı geçersiz, silinmiş ya da kısıtlı. */
  BadKey,
  /** Ücretsiz kullanım sınırı doldu. */
  Quota,
  Busy,
  Offline,
  AiFailed,
}

class ScanException(val problem: ScanProblem, detail: String? = null) : Exception(detail ?: problem.name)
