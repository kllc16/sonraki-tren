package com.sonrakitren.app.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class WalkTest {
  private val general = ColorLimits(yellowFrom = 12, redFrom = 3)

  @Test
  fun withoutWalkGeneralLimitsStay() {
    assertEquals(general, general.forWalk(null))
    assertEquals(general, general.forWalk(0))
    assertEquals(general, general.forWalk(999))
  }

  @Test
  fun redMeansTooLateToWalk() {
    val limits = general.forWalk(8)
    assertEquals(Phase.Hurry, limits.phaseFor(8))
    assertEquals(Phase.Ready, limits.phaseFor(9))
    assertEquals(Phase.Ready, limits.phaseFor(13))
    assertEquals(Phase.Relaxed, limits.phaseFor(14))
  }

  @Test fun everyChoiceIsValid() = WalkRange.forEach { general.forWalk(it) }

  @Test
  fun directionsOfOneStationShareTheWalk() {
    assertEquals(SampleRoutes[0].stationKey, SampleRoutes[1].stationKey)
    assertNotEquals(SampleRoutes[0].stationKey, SampleRoutes[0].copy(id = "sıhhiye|kayaş").stationKey)
  }
}
