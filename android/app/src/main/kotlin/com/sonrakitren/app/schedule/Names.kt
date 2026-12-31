package com.sonrakitren.app.schedule

import java.text.Normalizer
import java.util.Locale

/** Tabela hangi durakta olduğunu yazmaz; adı yazarken önerilsin diye Başkentray durakları hazır durur. */
val KnownStations =
  listOf(
    "Sincan", "Lale", "Elvankent", "Eryaman", "Özgüneş", "Etimesgut", "Havadurağı", "Yıldırım", "Behiçbey", "Motor Durağı", "Gazi", "Gazi Mahallesi",
    "Hipodrom", "Ankara", "Yenişehir", "Kurtuluş", "Cebeci", "Demirlibahçe", "Saimekadın", "Mamak", "Bağderesi", "Üreğil", "Köstence", "Kayaş",
  )

/** Hattın iki ucu: yön adı olarak yalnız bunlar geçer. */
val KnownDirections = listOf("Kayaş", "Sincan")

/** Tarifede başka adla geçen duraklar, [nameKey] ile. */
private val otherNames = mapOf("eryaman yht" to "Eryaman")

private val turkish = Locale.forLanguageTag("tr")
private val marks = Regex("\\p{Mn}+")

/** Büyük harf, Türkçe harf ve boşluk farkını siler: "KAYAS" ile "Kayaş" aynı addır. */
fun nameKey(name: String): String =
  Normalizer.normalize(name.trim().lowercase(turkish), Normalizer.Form.NFD).replace(marks, "").replace('ı', 'i').replace(Regex("\\s+"), " ")

/** "ozgunes" ya da "KAYAS" yazılınca bilinen adı verir; yoksa yanlış yazım ayrı bir durak sayılırdı. */
fun properName(name: String, saved: List<String> = emptyList()): String {
  val key = nameKey(name)
  return (saved + KnownStations).find { nameKey(it) == key } ?: otherNames[key] ?: name.trim()
}

/** Ad kutusunun altındaki öneriler: boşken [quick], yazarken başı uyanlar. Ad tamamsa öneri kalmaz. */
fun suggestedNames(typed: String, quick: List<String>): List<String> {
  val key = nameKey(typed)
  if (key.isEmpty()) return quick.distinctBy(::nameKey).take(4)
  val names = (quick + KnownStations).distinctBy(::nameKey)
  if (typed.trim() in names) return emptyList()
  return names.filter { nameKey(it).startsWith(key) }.take(3)
}

private val stationWord = Regex("""\s+(durağı|durak)$""", RegexOption.IGNORE_CASE)

/**
 * Durağın adı ve ardından gelen "durağı" sözü. Ad bölünmez: "Havadurağı" bir addır, "Havadurağı durağı" olur. Yalnız
 * söz zaten ayrı yazıldıysa ("Motor Durağı") ikinci kez eklenmez.
 */
fun stationParts(station: String): Pair<String, String> = station.trim().replace(stationWord, "") to " durağı"
