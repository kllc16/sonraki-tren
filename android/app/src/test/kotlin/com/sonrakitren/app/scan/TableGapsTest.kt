package com.sonrakitren.app.scan

import com.sonrakitren.app.schedule.SampleRoutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TableGapsTest {
  private val kayas = SampleRoutes[0].weekday!!

  @Test
  fun wholeSigns_giveNoWarning() {
    SampleRoutes.forEach { assertFalse(gapsIn(it.weekday!!).any) }
    // Saatte bir trenli sakin bir hat da eksik sayılmamalı.
    assertFalse(gapsIn((6..23).map { it * 60 }).any)
  }

  @Test
  fun croppedSigns_areNoticed() {
    assertEquals(TableGaps(earlyEnd = 11 * 60 + 27), gapsIn(kayas.take(25)))
    assertEquals(TableGaps(lateStart = 11 * 60 + 42), gapsIn(kayas.drop(25)))
    val bottomCut = kayas.filterIndexed { i, _ -> i % 25 < 15 }
    assertEquals(9 * 60 to 11 * 60 + 42, gapsIn(bottomCut).hole)
  }

  @Test
  fun emptyAndSingle_areSafe() {
    assertFalse(gapsIn(emptyList()).any)
    assertEquals(TableGaps(lateStart = 600, earlyEnd = 600), gapsIn(listOf(600)))
  }
}
