package com.sonrakitren.app.schedule

import android.content.Context
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Gece 03:00'ten önceki trenler bir önceki günün son seferleri sayılır. */
private const val SERVICE_DAY_START = 3 * 60

/** Günün dakikalarını sefer günü sırasına koyar ve tekrarları atar. */
fun serviceDayOf(minutesOfDay: Collection<Int>): List<Int> =
  minutesOfDay.map { if (it < SERVICE_DAY_START) it + MINUTES_PER_DAY else it }.distinct().sorted()

/** Her gün aynı saatlerle çalışan yön. */
fun routeOf(station: String, direction: String, minutesOfDay: Collection<Int>): Route =
  routeOf(station, direction, weekday = minutesOfDay, weekend = minutesOfDay)

/** Boş tablo, eklenmemiş sayılır. */
fun routeOf(station: String, direction: String, weekday: Collection<Int>, weekend: Collection<Int>): Route {
  val cleanStation = station.toSingleLine()
  val cleanDirection = direction.toSingleLine()
  return Route(
    id = "$cleanStation|$cleanDirection".lowercase(java.util.Locale.forLanguageTag("tr")),
    station = cleanStation,
    direction = cleanDirection,
    weekday = serviceDayOf(weekday).ifEmpty { null },
    weekend = serviceDayOf(weekend).ifEmpty { null },
  )
}

private fun String.toSingleLine() = trim().replace(Regex("\\s+"), " ")

/** Yeni taranan saatleri yalnızca seçilen günlere yazar, öteki günlerin kayıtlı saatleri korunur. */
fun List<Route>.withScanned(scanned: List<Route>, days: Days): List<Route> =
  withUpdated(
    scanned.map { route ->
      val saved = find { it.id == route.id }
      when (days) {
        Days.All -> route
        Days.Weekday -> route.copy(weekend = saved?.weekend)
        Days.Weekend -> route.copy(weekday = saved?.weekday)
      }
    }
  )

/** Yönü listede [by] sıra kaydırır; uçlarda yerinde kalır. */
fun List<Route>.moved(id: String, by: Int): List<Route> {
  val from = indexOfFirst { it.id == id }
  val to = from + by
  if (from < 0 || to !in indices) return this
  return toMutableList().apply { add(to, removeAt(from)) }
}

/** Yönleri [ids] sırasına dizer. Listede olmayan yön kaybolmaz, sona eklenir. */
fun List<Route>.ordered(ids: List<String>): List<Route> {
  val rank = ids.withIndex().associate { (index, id) -> id to index }
  return sortedBy { rank[it.id] ?: ids.size }
}

/** Aynı durak ve yön yeniden taranırsa eskisinin yerini alır, sırası değişmez. */
fun List<Route>.withUpdated(new: List<Route>): List<Route> {
  val byId = new.associateBy { it.id }
  return map { byId[it.id] ?: it } + new.filter { route -> none { it.id == route.id } }
}

/** Uygulamanın ve widget'ın gösterdiği yönler; hiç kayıt yapılmamışsa boş. */
fun savedRoutes(context: Context): List<Route> = routeStore(context).load().orEmpty()

fun routeStore(context: Context) = RouteStore(context.filesDir.resolve("routes.tsv"))

/** Eski dosyanın yerine tek adımda geçer. File.renameTo, Windows'ta var olan dosyanın üstüne yazmaz ve testler orada kalırdı. */
internal fun File.replace(old: File) {
  Files.move(toPath(), old.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
}

/** Kayıtlı yönler: her satırda durak, yön, hafta içi ve hafta sonu saatleri, aralarında sekme. */
class RouteStore(private val file: File) {
  /** Hiç kayıt yapılmamışsa null. */
  fun load(): List<Route>? {
    if (!file.exists()) return null
    return file.readLines().mapNotNull { line ->
      // Bozuk bir satır diğer yönlerin de kaybolmasına yol açmamalı.
      runCatching {
          val cells = line.split('\t')
          val weekday = parseTimes(cells[2])
          // İlk sürüm tek tablo yazıyordu; o saatler her gün için geçerliydi.
          val weekend = if (cells.size > 3) parseTimes(cells[3]) else weekday
          routeOf(cells[0], cells[1], weekday, weekend)
        }
        .getOrNull()
    }
  }

  private fun parseTimes(cell: String) = cell.split(' ').filter { it.isNotEmpty() }.map { it.toInt() % MINUTES_PER_DAY }

  fun save(routes: List<Route>) {
    val temporary = File(file.path + ".tmp")
    temporary.writeText(
      routes.joinToString("\n") { route ->
        listOf(route.station, route.direction, route.weekday.orEmpty().joinToString(" "), route.weekend.orEmpty().joinToString(" "))
          .joinToString("\t")
      }
    )
    temporary.replace(file)
  }
}
