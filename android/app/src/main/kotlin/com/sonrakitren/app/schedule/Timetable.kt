package com.sonrakitren.app.schedule

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * Durak, oradan gidilen yön ve o yöne kalkışlar (günün dakikaları). Aynı yönde bütün durakların n. saati aynı trenindir.
 * Hattın son durağında yön durağın kendi adıdır; oradaki saatler kalkış değil varıştır.
 */
typealias StationTimes = Map<String, Map<String, List<Int>>>

/** PDF'ten okunan bütün hat. Yüklenmemiş günün tablosu boştur. */
data class Timetable(val weekday: StationTimes = emptyMap(), val weekend: StationTimes = emptyMap()) {
  val isEmpty
    get() = weekday.isEmpty() && weekend.isEmpty()

  /** Hangi günlerin PDF'i yüklü; hiçbiri değilse null. */
  val days: Days?
    get() = if (isEmpty) null else if (weekend.isEmpty()) Days.Weekday else if (weekday.isEmpty()) Days.Weekend else Days.All

  /** Hattaki sırasıyla duraklar; bilinmeyen durak sona gelir. */
  val stations: List<String>
    get() = (weekday.keys + weekend.keys).sortedBy { station -> KnownStations.indexOf(station).let { if (it < 0) KnownStations.size else it } }

  /** Yalnız [new] içinde dolu olan günler değişir. */
  operator fun plus(new: Timetable) = Timetable(new.weekday.ifEmpty { weekday }, new.weekend.ifEmpty { weekend })
}

/** Kullanıcının "eryaman yht" yazdığı durak da tarifedeki "Eryaman"dır. */
private fun sameName(a: String, b: String) = nameKey(properName(a)) == nameKey(properName(b))

fun Route.isAt(station: String) = sameName(this.station, station)

private fun StationTimes.timesOf(route: Route): List<Int>? =
  entries.find { route.isAt(it.key) }?.value?.entries?.find { sameName(it.key, route.direction) }?.value

/** Durağın bütün yönleri. Tarifede olmayan günün daha önce kaydedilmiş saatleri korunur. */
fun Timetable.routesFor(station: String, saved: List<Route>): List<Route> {
  val onWeekday = weekday[station].orEmpty()
  val onWeekend = weekend[station].orEmpty()
  return (onWeekday.keys + onWeekend.keys).filter { it != station }.map { direction ->
    val old = saved.find { it.isAt(station) && sameName(it.direction, direction) }
    val route = routeOf(old?.station ?: station, old?.direction ?: direction, onWeekday[direction].orEmpty(), onWeekend[direction].orEmpty())
    route.copy(weekday = route.weekday ?: old?.weekday, weekend = route.weekend ?: old?.weekend)
  }
}

/** Yeni tarife yüklenince kayıtlı yönlerin saatleri de yenilenir; adları ve sıraları değişmez. */
fun List<Route>.withTimetable(new: Timetable): List<Route> = map { route ->
  route.copy(
    weekday = new.weekday.timesOf(route)?.let(::serviceDayOf) ?: route.weekday,
    weekend = new.weekend.timesOf(route)?.let(::serviceDayOf) ?: route.weekend,
  )
}

/** Bir trenin binilen ve inilen duraktaki saatleri. Sefer gününün dakikalarıdır: 00:07, 1447 olur. */
data class Trip(val departure: Int, val arrival: Int)

/** Günün [from] durağından [to] durağına giden bütün trenleri; yön duraklardan bulunur. */
fun Timetable.trips(from: String, to: String, days: Days): List<Trip> {
  val table = if (days == Days.Weekend) weekend else weekday
  val arrivals = table[to].orEmpty()
  return table[from].orEmpty().firstNotNullOfOrNull { (direction, departures) -> arrivals[direction]?.let { tripsOf(departures, it) } }.orEmpty()
}

/** Ters yönde "yol" bir güne yakın çıkar; o trenler [to] durağından daha önce geçmiştir. */
private fun tripsOf(departures: List<Int>, arrivals: List<Int>): List<Trip>? {
  if (departures.size != arrivals.size) return null
  return departures.zip(arrivals) { from, to ->
    val travel = Math.floorMod(to - from, MINUTES_PER_DAY)
    if (travel !in 1..LONGEST_TRAVEL) return null
    val departure = serviceDayOf(listOf(from)).single()
    Trip(departure, departure + travel)
  }
}

/** Bütün hat 49 dakika sürüyor. */
private const val LONGEST_TRAVEL = 3 * 60

/** [from] durağından gidilebilen duraklar, hattaki sırasıyla. */
fun Timetable.stationsFrom(from: String): List<String> = stations.filter { trips(from, it, Days.Weekday).isNotEmpty() || trips(from, it, Days.Weekend).isNotEmpty() }

/** Yönün gittiği yolda, binilenden sonraki duraklar; yakından uzağa. Tarifede olmayan durakta boştur. */
fun Timetable.destinationsOf(route: Route): List<String> =
  listOf(weekday, weekend).firstNotNullOfOrNull { table ->
    val departures = table.timesOf(route) ?: return@firstNotNullOfOrNull null
    table.mapNotNull { (station, directions) ->
      directions.entries.find { sameName(it.key, route.direction) }?.value?.let { tripsOf(departures, it) }?.firstOrNull()?.let { station to it.arrival }
    }.sortedBy { it.second }.map { it.first }
  }.orEmpty()

/** Kalkış saatinden [destination] durağına varış saati. Elle değiştirilen kalkışın karşılığı yoktur. */
fun Timetable.arrivalsOf(route: Route, destination: String, days: Days): Map<String, String> {
  val table = (if (days == Days.Weekend) weekend else weekday).ifEmpty { if (days == Days.All) weekend else emptyMap() }
  val departures = table.timesOf(route) ?: return emptyMap()
  val arrivals = table[destination]?.entries?.find { sameName(it.key, route.direction) }?.value ?: return emptyMap()
  return tripsOf(departures, arrivals).orEmpty().associate { formatTime(it.departure) to formatTime(it.arrival) }
}

/** [deadline] saatine yetişen son trenler, en geci başta. */
fun List<Trip>.latestBy(deadline: Int, count: Int = 3): List<Trip> {
  val limit = serviceDayOf(listOf(deadline)).single()
  return filter { it.arrival <= limit }.takeLast(count).reversed()
}

/** Tarifenin JSON dosyası: {"weekday": {"Mamak": {"Kayaş": ["06:42", ...]}}, "weekend": {...}} */
class TimetableStore(private val file: File) {
  /** Dosya yoksa ya da bozuksa boş tarife. */
  fun load(): Timetable =
    runCatching { JSONObject(file.readText()).let { Timetable(it.stationTimes("weekday"), it.stationTimes("weekend")) } }.getOrDefault(Timetable())

  fun save(timetable: Timetable) {
    val temporary = File(file.path + ".tmp")
    temporary.writeText(JSONObject().put("weekday", timetable.weekday.toJson()).put("weekend", timetable.weekend.toJson()).toString())
    temporary.replace(file)
  }

  private fun StationTimes.toJson() =
    JSONObject().also { stations ->
      for ((station, directions) in this) {
        val json = JSONObject()
        for ((direction, times) in directions) json.put(direction, JSONArray(times.map(::formatTime)))
        stations.put(station, json)
      }
    }

  private fun JSONObject.stationTimes(day: String): StationTimes {
    val stations = getJSONObject(day)
    return stations.keys().asSequence().associateWith { station ->
      val directions = stations.getJSONObject(station)
      directions.keys().asSequence().associateWith { direction ->
        val times = directions.getJSONArray(direction)
        List(times.length()) { parseDepartures(times.getString(it)).single() }
      }
    }
  }
}
