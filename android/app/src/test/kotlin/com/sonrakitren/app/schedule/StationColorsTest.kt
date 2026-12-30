package com.sonrakitren.app.schedule

import androidx.compose.ui.graphics.luminance
import com.sonrakitren.app.ui.SignColors
import com.sonrakitren.app.ui.StationPalette
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StationColorsTest {
  private val stations = KnownStations.map { nameKey(it) }

  @Test
  fun stations_neverShareAColorWhileThereAreEnough() {
    repeat(200) { seed ->
      var colors = emptyMap<String, Int>()
      for (count in 1..STATION_COLORS) {
        val next = colorsFor(stations.shuffled(Random(seed)).take(count), colors, Random(seed * 31 + count))
        assertEquals(count, next.values.toSet().size)
        colors.forEach { (station, color) -> assertEquals("eski renk değişti", color, next[station]) }
        colors = next
      }
    }
  }

  @Test
  fun moreStationsThanColors_areSpreadEvenly() {
    val colors = colorsFor(stations, emptyMap())
    assertEquals(24, colors.size)
    assertTrue(colors.values.groupBy { it }.all { it.value.size == 3 })
    assertEquals("yeniden açınca renkler değişti", colors, colorsFor(stations, colors))
  }

  @Test
  fun returningStation_givesWayIfItsColorIsTaken() {
    val colors = colorsFor(listOf("a", "b"), mapOf("a" to 3, "b" to 3))
    assertEquals(3, colors["a"])
    assertTrue(colors["b"] != 3)
  }

  /** Tabela hep lacivert olduğundan kırmızı, sarı ve yeşil ekranların hepsinde aynı okunur. */
  @Test
  fun everyColor_isEasyToReadOnItsPlate() {
    assertEquals(STATION_COLORS, StationPalette.size)
    for (color in StationPalette) {
      val contrast = (color.luminance() + 0.05f) / (SignColors.Navy.luminance() + 0.05f)
      assertTrue("$color $contrast", contrast >= 7f)
    }
  }

  @Test
  fun wholeName_isColoredAndTheWordFollows() {
    for (name in listOf("Özgüneş", "Havadurağı", "Durakbaşı", "Durak", "Yeni Sanayi Mahallesi")) assertEquals(name to " durağı", stationParts(name))
    assertEquals("ayrı yazılmış söz tekrarlandı", "Motor" to " durağı", stationParts("Motor Durağı"))
    assertEquals("Özgüneş" to " durağı", stationParts("Özgüneş durağı "))
  }
}
