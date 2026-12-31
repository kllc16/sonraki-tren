package com.sonrakitren.app.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TimetableTest {
  @get:Rule val folder = TemporaryFolder()

  private val weekday = mapOf("Eryaman" to mapOf("Sincan" to listOf(400, 415, 13), "Kayaş" to listOf(366)), "Sincan" to mapOf("Kayaş" to listOf(360)))
  private val weekend = mapOf("Eryaman" to mapOf("Sincan" to listOf(420), "Kayaş" to listOf(430)))

  @Test
  fun json_comesBackTheSame() {
    val file = folder.root.resolve("tarife.json")
    val store = TimetableStore(file)
    assertTrue(store.load().isEmpty)
    store.save(Timetable(weekday, weekend))
    assertEquals(Timetable(weekday, weekend), store.load())
    assertTrue("06:40" in file.readText())
    file.writeText("{bozuk")
    assertTrue(store.load().isEmpty)
  }

  @Test
  fun newPdf_replacesOnlyItsOwnDays() {
    val later = mapOf("Eryaman" to mapOf("Sincan" to listOf(500)))
    assertEquals(Timetable(weekday, later), Timetable(weekday, weekend) + Timetable(weekend = later))
  }

  @Test
  fun pdfsLoadedOneByOne_keepEachOther() {
    val store = TimetableStore(folder.root.resolve("tarife.json"))
    assertNull(store.load().days)
    val first = Timetable(weekend = weekend)
    store.save(store.load() + first)
    assertEquals(Days.Weekend, store.load().days)
    val saved = store.load().routesFor("Eryaman", emptyList())

    val second = Timetable(weekday = weekday)
    store.save(store.load() + second)
    assertEquals(Days.All, store.load().days)
    assertEquals(store.load().routesFor("Eryaman", emptyList()).toSet(), saved.withTimetable(second).toSet())
  }

  @Test
  fun stations_followTheLine() {
    assertEquals(listOf("Sincan", "Eryaman"), Timetable(weekday).stations)
  }

  @Test
  fun pickedStation_getsBothDirectionsAndDays() {
    val routes = Timetable(weekday, weekend).routesFor("Eryaman", emptyList())
    assertEquals(listOf(routeOf("Eryaman", "Sincan", listOf(400, 415, 13), listOf(420)), routeOf("Eryaman", "Kayaş", listOf(366), listOf(430))), routes)
    assertEquals(listOf(400, 415, 1453), routes.first().weekday)
  }

  @Test
  fun pickedStation_keepsSavedDaysThePdfDoesNotHave() {
    val saved = routeOf("Eryaman YHT", "sincan", emptyList(), listOf(700))
    val route = Timetable(weekday).routesFor("Eryaman", listOf(saved)).first()
    assertEquals(saved.id, route.id)
    assertEquals(listOf(700), route.weekend)
  }

  /** Mamak → Ankara → Sincan ve dönüşü; ikişer tren, ikincisi gece yarısını geçer. */
  private val line =
    Timetable(
      weekday =
        mapOf(
          "Mamak" to mapOf("Sincan" to listOf(400, 1430), "Mamak" to listOf(440, 20)),
          "Ankara" to mapOf("Sincan" to listOf(413, 3), "Mamak" to listOf(427, 7)),
          "Sincan" to mapOf("Sincan" to listOf(442, 32), "Mamak" to listOf(398, 1418)),
        )
    )

  @Test
  fun trips_findTheirDirection() {
    assertEquals(listOf(Trip(400, 413), Trip(1430, 1443)), line.trips("Mamak", "Ankara", Days.Weekday))
    assertEquals(listOf(Trip(427, 440), Trip(1447, 1460)), line.trips("Ankara", "Mamak", Days.Weekday))
    assertEquals(listOf(Trip(400, 442), Trip(1430, 1472)), line.trips("Mamak", "Sincan", Days.Weekday))
    assertTrue(line.trips("Ankara", "Ankara", Days.Weekday).isEmpty())
    assertTrue(line.trips("Mamak", "Ankara", Days.Weekend).isEmpty())
    assertEquals(listOf("Sincan", "Mamak"), line.stationsFrom("Ankara"))
  }

  @Test
  fun destinations_areOnlyAhead_nearestFirst() {
    assertEquals(listOf("Ankara", "Sincan"), line.destinationsOf(routeOf("mamak", "Sincan", listOf(400))))
    assertEquals(listOf("Mamak"), line.destinationsOf(routeOf("Ankara", "Mamak", listOf(427))))
    assertTrue(line.destinationsOf(routeOf("Gazi", "Sincan", listOf(400))).isEmpty())
  }

  @Test
  fun arrivals_areFoundByDeparture() {
    val route = routeOf("Mamak", "Sincan", listOf(400, 1430))
    assertEquals(mapOf("06:40" to "06:53", "23:50" to "00:03"), line.arrivalsOf(route, "Ankara", Days.Weekday))
    assertEquals(line.arrivalsOf(route, "Ankara", Days.Weekday), line.arrivalsOf(route, "Ankara", Days.All))
    assertTrue(line.arrivalsOf(route, "Ankara", Days.Weekend).isEmpty())
  }

  @Test
  fun latestTrain_arrivesInTime() {
    val trips = line.trips("Mamak", "Ankara", Days.Weekday)
    assertEquals(listOf(Trip(400, 413)), trips.latestBy(413))
    assertTrue(trips.latestBy(412).isEmpty())
    assertEquals(listOf(Trip(1430, 1443), Trip(400, 413)), trips.latestBy(5))
  }

  @Test
  fun newPdf_refreshesSavedRoutes() {
    val saved = listOf(routeOf("Mamak", "Kayaş", listOf(1)), routeOf("Eryaman YHT", "Sincan", listOf(2), listOf(3)))
    val updated = saved.withTimetable(Timetable(weekday))
    assertEquals(saved[0], updated[0])
    assertEquals(saved[1].copy(weekday = listOf(400, 415, 1453)), updated[1])
  }
}
