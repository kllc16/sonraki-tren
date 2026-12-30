package com.sonrakitren.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverviewGridTest {
  private fun grid(count: Int, columns: Int = 3, size: Size = Size(1440f, 3088f)) =
    OverviewGrid(size, count, columns, pageGap = 70f, gap = 50f, edge = 105f, stop = 70f, label = 308f, top = 280f, bottom = 84f)

  @Test
  fun cards_neverOverlapAndStayInsideTheScreen() {
    for (columns in 2..5) for (size in listOf(Size(1440f, 3088f), Size(1080f, 1920f), Size(2200f, 1400f))) {
      val grid = grid(23, columns, size)
      val cards = (0 until 23).map { Rect(grid.slot(it), grid.card) }
      for (card in cards) assertTrue(card.left >= 0 && card.right <= size.width && card.width > 0 && card.height > 0)
      for (a in cards.indices) for (b in 0 until a) assertFalse("$a ile $b üst üste", cards[a].overlaps(cards[b]))
    }
  }

  @Test
  fun fewCards_needNoScrolling() {
    assertEquals(0f, grid(3).maxScroll, 0f)
    assertTrue(grid(15).maxScroll > 0f)
  }

  @Test
  fun lastCardAndItsLabel_canBeScrolledIntoView() {
    val grid = grid(15)
    val bottom = grid.slot(14).y + grid.card.height + grid.label - grid.maxScroll
    assertTrue(bottom <= grid.screen.height - grid.bottom)
    for (index in 0 until 15) {
      val scroll = grid.scrollToShow(index)
      assertTrue(scroll in 0f..grid.maxScroll)
      assertTrue(grid.isNearView(index, scroll))
    }
  }

  @Test
  fun card_takesTheSlotItIsOver() {
    val grid = grid(9)
    for (from in 1..8) for (to in 1..8) assertEquals(to, grid.slotFor(grid.slot(to), from))
    // Ana ekran kartının yeri (0) alınamaz; en yakın yer hemen yanıdır.
    assertEquals(1, grid.slotFor(grid.slot(0), 8))
  }

  /** Çizimdeki hat: üst satır sağa, alttaki sola gider; yan yana gelecek ekranlar hep komşudur. */
  @Test
  fun line_windsBackAtTheEndOfEachRow() {
    val grid = grid(8)
    fun column(index: Int) = (0..2).first { grid.slot(it).x == grid.slot(index).x }
    assertEquals(listOf(0, 1, 2, 2, 1, 0, 0, 1), (0..7).map(::column))
    for (index in 1..7) {
      val (from, to) = grid.stopAt(index - 1) to grid.stopAt(index)
      assertTrue("$index", from.x == to.x || from.y == to.y)
      assertTrue(to.y > grid.slot(index).y + grid.card.height)
    }
  }

  @Test
  fun tremblingFinger_doesNotFlipCards() {
    val grid = grid(5)
    val middle = (grid.slot(1) + grid.slot(2)) / 2f
    for (current in 1..2) for (tremor in -10..10) {
      assertEquals(current, grid.slotFor(middle + Offset(tremor.toFloat(), 0f), current))
    }
  }

  @Test
  fun release_followsTheFinger() {
    assertTrue(opensOnRelease(0.05f, velocityDp = 900f, wasOpen = false))
    assertFalse(opensOnRelease(0.95f, velocityDp = -900f, wasOpen = true))
    assertFalse(opensOnRelease(0.2f, velocityDp = 0f, wasOpen = false))
    assertTrue(opensOnRelease(0.4f, velocityDp = 0f, wasOpen = false))
    assertTrue(opensOnRelease(0.8f, velocityDp = 0f, wasOpen = true))
    assertFalse(opensOnRelease(0.6f, velocityDp = 0f, wasOpen = true))
  }
}
