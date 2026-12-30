package com.sonrakitren.app.scan

import android.content.Context
import androidx.core.content.edit

private const val KEY = "key"

/** Kullanıcının kendi Gemini anahtarı. Yalnızca bu telefonda durur; dosyası yedeklemenin dışındadır (backup_rules.xml). */
class GeminiKeyStore(context: Context) {
  private val saved = context.getSharedPreferences("gemini", Context.MODE_PRIVATE)

  fun load(): String? = saved.getString(KEY, null)

  fun save(key: String) = saved.edit { putString(KEY, key) }

  fun clear() = saved.edit { clear() }
}

/** Yapıştırırken araya giren boşluk ve satır sonları atılır; anahtara benzemiyorsa null. */
fun cleanGeminiKey(typed: String): String? =
  typed.filterNot(Char::isWhitespace).takeIf { key -> key.length in 20..400 && key.all { it.isLetterOrDigit() && it.code < 128 || it in "-_." } }
