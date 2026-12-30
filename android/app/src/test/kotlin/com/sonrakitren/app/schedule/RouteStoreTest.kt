package com.sonrakitren.app.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RouteStoreTest {
  @get:Rule val folder = TemporaryFolder()

  private val store by lazy { RouteStore(folder.root.resolve("routes.tsv")) }

  @Test
  fun savedRoutes_comeBackTheSame() {
    assertNull(store.load())
    store.save(SampleRoutes)
    assertEquals(SampleRoutes, store.load())
    store.save(emptyList())
    assertEquals(emptyList<Route>(), store.load())
  }

  @Test
  fun brokenLine_doesNotLoseOthers() {
    folder.root.resolve("routes.tsv").writeText("bozuk\nAnkara\tKayaş\t400 415 7")
    assertEquals(listOf(routeOf("Ankara", "Kayaş", listOf(400, 415, 7))), store.load())
    assertEquals(listOf(400, 415, 1447), store.load()!!.single().weekday)
  }

  @Test
  fun rescanningSameDirection_replacesIt() {
    val rescanned = routeOf(" Havadurağı ", "SİNCAN", listOf(400))
    val updated = SampleRoutes.withUpdated(listOf(rescanned, routeOf("Ankara", "Kayaş", listOf(500))))
    assertEquals(listOf("Kayaş", "SİNCAN", "Kayaş"), updated.map { it.direction })
    assertEquals(listOf(400), updated[1].weekday)
  }

  private val weekdayTimes = listOf(400, 415)
  private val weekendTimes = listOf(500, 530)

  @Test
  fun bothTables_comeBackTheSame() {
    val routes =
      listOf(
        routeOf("A", "Kayaş", weekdayTimes, weekendTimes),
        routeOf("B", "Kayaş", weekdayTimes, emptyList()),
        routeOf("C", "Kayaş", emptyList(), weekendTimes),
      )
    store.save(routes)
    assertEquals(routes, store.load())
  }

  @Test
  fun firstVersionFile_isValidEveryDay() {
    folder.root.resolve("routes.tsv").writeText("Ankara\tKayaş\t400 415")
    assertEquals(listOf(routeOf("Ankara", "Kayaş", weekdayTimes)), store.load())
  }

  @Test
  fun scanningOneTable_keepsTheOther() {
    val scanned = listOf(routeOf("Ankara", "Kayaş", weekendTimes))
    val saved = listOf(routeOf("Ankara", "Kayaş", weekdayTimes))
    assertEquals(listOf(routeOf("Ankara", "Kayaş", weekdayTimes, weekendTimes)), saved.withScanned(scanned, Days.Weekend))
    assertEquals(listOf(routeOf("Ankara", "Kayaş", weekendTimes, weekdayTimes)), saved.withScanned(scanned, Days.Weekday))
    assertEquals(scanned, saved.withScanned(scanned, Days.All))
    assertEquals(listOf(routeOf("Ankara", "Kayaş", emptyList(), weekendTimes)), emptyList<Route>().withScanned(scanned, Days.Weekend))
  }

  @Test
  fun moving_stopsAtTheEnds() {
    val (kayas, sincan) = SampleRoutes
    assertEquals(listOf(sincan, kayas), SampleRoutes.moved(kayas.id, 1))
    assertEquals(SampleRoutes, SampleRoutes.moved(kayas.id, -1))
    assertEquals(SampleRoutes, SampleRoutes.moved(sincan.id, 1))
    assertEquals(SampleRoutes, SampleRoutes.moved("yok", 1))
  }

  @Test
  fun ordering_neverLosesARoute() {
    val (kayas, sincan) = SampleRoutes
    val extra = routeOf("Ankara", "Kayaş", weekdayTimes)
    val all = listOf(kayas, sincan, extra)
    assertEquals(listOf(extra, kayas, sincan), all.ordered(listOf(extra.id, kayas.id, sincan.id)))
    assertEquals(listOf(sincan, kayas, extra), all.ordered(listOf("silinmiş", sincan.id)))
    assertEquals(all, all.ordered(emptyList()))
  }
}
