package com.sonrakitren.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TypedTimeTest {
  @Test
  fun colon_isAddedWhileTyping() {
    assertEquals(listOf("", "1", "18", "18:4", "18:46"), listOf("", "1", "18", "184", "18:46").map(::formatTyped))
    assertEquals("18:46", formatTyped("18:467"))
    assertEquals("18", formatTyped("18:"))
  }

  @Test
  fun onlyCompleteValidTimes_areAccepted() {
    assertEquals(18 * 60 + 46, typedMinuteOfDay("18:46"))
    assertEquals(7, typedMinuteOfDay("00:07"))
    for (text in listOf("", "06", "06:2", "24:00", "18:60")) assertNull(text, typedMinuteOfDay(text))
  }
}
