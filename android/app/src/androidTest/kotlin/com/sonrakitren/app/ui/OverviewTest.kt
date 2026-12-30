package com.sonrakitren.app.ui

import androidx.compose.ui.test.swipeRight
import java.util.concurrent.TimeUnit
import androidx.test.espresso.IdlingPolicies
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Paneli gerçek dokunuşlarla dener. */
class OverviewTest {
  @get:Rule val rule = createComposeRule()

  private fun bench(count: Int, start: Int = 1) = PagerBench(rule, count, start)

  private fun px(dp: Int) = with(rule.density) { dp.dp.toPx() }

  @Test
  fun longPull_opensPanelWithEveryScreen() {
    val b = bench(3)
    b.open()
    for (id in b.ids + HOME) b.card(id).assertIsDisplayed()
  }

  @Test
  fun shortPull_returnsToTheSamePage() {
    val b = bench(3, start = 2)
    b.pull(px(70))
    b.assertShowing(b.id(2))
  }

  @Test
  fun quickShortFlick_opens() {
    val b = bench(3)
    b.touch {
      down(Offset(centerX, height * 0.3f))
      repeat(5) { moveBy(Offset(0f, 28.dp.toPx()), 8) }
      up()
    }
    rule.waitForIdle()
    assertTrue(b.isOpen)
  }

  @Test
  fun pushingUpOnAPage_doesNothing() {
    val b = bench(3)
    b.pull(-px(200))
    b.assertShowing(b.id(1))
  }

  @Test
  fun tappingACard_opensThatPage() {
    val b = bench(4)
    for (n in listOf(3, 1, 4, 2)) {
      b.open()
      val point = b.point(b.id(n))
      b.touch { down(point); up() }
      b.assertShowing(b.id(n))
      assertEquals(b.id(n), b.settled)
    }
  }

  @Test
  fun homeCard_opensHome() {
    val b = bench(2)
    b.open()
    val point = b.point(HOME)
    b.touch { down(point); up() }
    rule.waitForIdle()
    assertFalse(b.isOpen)
    rule.onNodeWithText("Düğme").performClick()
    assertEquals(1, b.homeClicks)
  }

  @Test
  fun emptySpaceBackAndPushUp_returnToTheSamePage() {
    val b = bench(2, start = 2)
    b.open()
    b.touch { down(Offset(width - 5f, height - 200f)); up() }
    b.assertShowing(b.id(2))
    b.open()
    Espresso.pressBack()
    b.assertShowing(b.id(2))
    b.open()
    b.pull(-px(260))
    b.assertShowing(b.id(2))
  }

  @Test
  fun draggingACard_reordersPagesAndSavesOnce() {
    val b = bench(4)
    b.open()
    b.drag(b.point(b.id(4)), b.point(b.id(1)))
    rule.waitForIdle()
    val expected = listOf(4, 1, 2, 3).map(b::id)
    assertEquals(listOf(expected), b.saves)
    assertTrue("bırakınca panel kapandı", b.isOpen)
    val point = b.point(b.id(4))
    b.touch { down(point); up() }
    b.assertShowing(b.id(4))
    for (n in 1..3) {
      b.swipeLeft()
      b.assertShowing(b.id(n))
      assertEquals(b.id(n), b.settled)
    }
  }

  @Test
  fun closingAfterReorder_staysOnThePageYouCameFrom() {
    val b = bench(4, start = 1)
    b.open()
    b.drag(b.point(b.id(3)), b.point(b.id(1)))
    rule.waitForIdle()
    Espresso.pressBack()
    b.assertShowing(b.id(1))
    assertEquals(b.id(1), b.settled)
  }

  @Test
  fun holdingWithoutMoving_neitherOpensNorSaves() {
    val b = bench(3)
    b.open()
    val point = b.point(b.id(2))
    b.touch { down(point); advanceEventTime(1200); up() }
    rule.waitForIdle()
    assertTrue(b.isOpen)
    assertEquals(0, b.saves.size)
  }

  @Test
  fun interruptedDrag_keepsTheOldOrder() {
    val b = bench(4)
    b.open()
    b.drag(b.point(b.id(1)), b.point(b.id(4)), release = false)
    b.touch { cancel() }
    rule.waitForIdle()
    assertEquals(0, b.saves.size)
    assertTrue(b.point(b.id(1)).x < b.point(b.id(2)).x)
  }

  @Test
  fun interruptedPull_doesNotStayHalfOpen() {
    val b = bench(3)
    b.pull(px(60), hold = true)
    b.touch { cancel() }
    b.assertShowing(b.id(1))
  }

  @Test
  fun sidewaysSwipe_stillChangesPages() {
    val b = bench(3)
    b.swipeLeft()
    b.assertShowing(b.id(2))
    // Hafif eğik kaydırma da yana kaydırmadır.
    b.touch {
      down(Offset(width * 0.85f, centerY))
      repeat(8) { moveBy(Offset(-width * 0.08f, 12f), 12) }
      up()
    }
    b.assertShowing(b.id(3))
  }

  @Test
  fun home_opensPanelOnlyFromItsTop() {
    val b = bench(2)
    b.open()
    val point = b.point(HOME)
    b.touch { down(point); up() }
    rule.waitForIdle()
    // Aşağı kaydırılmış ana ekranda aşağı çekmek yalnızca içeriği geri kaydırır.
    b.pull(-px(300))
    rule.waitForIdle()
    b.pull(px(500))
    rule.waitForIdle()
    assertFalse("içerik kayarken panel açıldı", b.isOpen)
    b.pull(px(500))
    rule.waitForIdle()
    assertTrue("en üstteyken açılmadı", b.isOpen)
  }

  /** Esnemiş kalan kenar ekranı durmadan yeniden çizdirir; o zaman bu test hiç bitmez. */
  @Test
  fun edgeStretchCaughtByAVerticalMove_isReleased() {
    val b = bench(2)
    fun TouchInjectionScope.swipeRight() {
      down(Offset(width * 0.15f, centerY))
      repeat(8) { moveBy(Offset(width * 0.09f, 0f), 12) }
      up()
    }
    b.touch { swipeRight() }
    rule.waitForIdle()
    for (distance in listOf(px(400), -px(200))) {
      b.touch {
        swipeRight()
        advanceEventTime(30)
        down(Offset(centerX, height * 0.4f))
        repeat(12) { moveBy(Offset(0f, distance / 12), 16) }
        up()
      }
      rule.waitForIdle()
      if (b.isOpen) Espresso.pressBack()
      rule.waitForIdle()
      assertFalse(b.isOpen)
    }
  }

  @Test
  fun closingPanel_canBeCaughtMidway() {
    val b = bench(3)
    b.open()
    val point = b.point(b.id(2))
    rule.mainClock.autoAdvance = false
    b.touch { down(point); up() }
    rule.mainClock.advanceTimeBy(120)
    assertTrue(b.isOpen)
    b.pull(px(300))
    rule.mainClock.autoAdvance = true
    rule.waitForIdle()
    assertTrue(b.isOpen)
    Espresso.pressBack()
    b.assertShowing(b.id(2))
  }

  @Test
  fun impatientSwipeWhileClosing_isNotLost() {
    val b = bench(3)
    b.open()
    val point = b.point(b.id(1))
    rule.mainClock.autoAdvance = false
    b.touch { down(point); up() }
    rule.mainClock.advanceTimeBy(160)
    b.swipeLeft()
    rule.mainClock.autoAdvance = true
    b.assertShowing(b.id(2))
  }

  @Test
  fun longList_dragFromEndToFront() {
    val b = bench(20, start = 20)
    b.open()
    val from = b.point(b.id(20))
    b.touch {
      down(from)
      advanceEventTime(700)
      repeat(15) { moveTo(from + (Offset(width * 0.2f, 20f) - from) * ((it + 1f) / 15), 16) }
      // Parmak üst kenarda bekler, liste başa kadar akar.
      repeat(500) { moveBy(Offset(if (it % 2 == 0) 1f else -1f, 0f), 16) }
      up()
    }
    rule.waitForIdle()
    assertEquals(1, b.saves.size)
    assertEquals(b.id(20), b.ids.first())
    assertEquals(20, b.ids.toSet().size)
    val point = b.point(b.id(20))
    b.touch { down(point); up() }
    b.assertShowing(b.id(20))
  }

  @Test
  fun longList_scrollsInsteadOfClosing() {
    val b = bench(20)
    b.open()
    b.pull(-px(400))
    rule.waitForIdle()
    assertTrue(b.isOpen)
    b.pull(px(200))
    rule.waitForIdle()
    assertTrue(b.isOpen)
  }

  @Test
  fun withoutRoutes_thereIsNoPanel() {
    val b = bench(0)
    b.pull(px(500))
    rule.waitForIdle()
    assertFalse(b.isOpen)
    rule.onNodeWithText("Düğme").performClick()
    assertEquals(1, b.homeClicks)
  }

  @Test
  fun singleRoute_hasNothingToSort() {
    val b = bench(1)
    b.open()
    rule.onAllNodesWithText("Sıralamak için basılı tutup sürükle").fetchSemanticsNodes().let { assertEquals(0, it.size) }
    b.drag(b.point(b.id(1)), b.point(HOME))
    rule.waitForIdle()
    assertEquals(0, b.saves.size)
  }

  @Test
  fun screenReader_canOpenSortAndChoose() {
    val b = bench(3)
    rule.onNodeWithContentDescription("Ekranlar").performClick()
    rule.waitForIdle()
    assertTrue(b.isOpen)
    val actions = b.card(b.id(3)).fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions)!!
    rule.runOnUiThread { assertTrue(actions.first { it.label == "Öne taşı" }.action()) }
    rule.waitForIdle()
    assertEquals(listOf(1, 3, 2).map(b::id), b.ids)
    b.card(b.id(3)).performSemanticsAction(SemanticsActions.OnClick)
    b.assertShowing(b.id(3))
  }

  @Test
  fun routesChangingWhileOpen_areFollowed() {
    val b = bench(4, start = 2)
    b.open()
    b.drag(b.point(b.id(2)), b.point(b.id(4)), release = false)
    b.routes = b.routes.filter { it.id != b.id(2) }
    rule.waitForIdle()
    b.touch { up() }
    rule.waitForIdle()
    b.card(b.id(2)).assertDoesNotExist()
    b.routes = b.routes + b.route(9)
    rule.waitForIdle()
    val point = b.point(b.id(9))
    b.touch { down(point); up() }
    b.assertShowing(b.id(9))
    b.open()
    b.routes = emptyList()
    rule.waitForIdle()
    assertFalse(b.isOpen)
    rule.onNodeWithText("Ana ekran").assertIsDisplayed()
  }

  @Test
  fun newlySavedRoute_opensEvenOverThePanel() {
    val b = bench(4)
    b.open()
    b.openRouteId = b.id(3)
    b.assertShowing(b.id(3))
  }

  @Test
  fun resizingWhileDragging_isSafe() {
    val b = bench(5)
    b.open()
    b.drag(b.point(b.id(1)), b.point(b.id(4)), release = false)
    b.heightFraction = 0.6f
    rule.waitForIdle()
    b.touch { up() }
    rule.waitForIdle()
    assertEquals(0, b.saves.size)
    val point = b.point(b.id(2))
    b.touch { down(point); up() }
    b.assertShowing(b.id(2))
  }

  @Test
  fun secondFinger_doesNotBreakDragging() {
    val b = bench(4)
    b.open()
    val from = b.point(b.id(1))
    val to = b.point(b.id(2))
    b.touch {
      down(0, from)
      advanceEventTime(700)
      moveTo(0, from + Offset(30f, 0f))
      down(1, Offset(centerX, height * 0.9f))
      repeat(10) {
        updatePointerTo(0, from + (to - from) * ((it + 1) / 10f))
        updatePointerBy(1, Offset(0f, -40f))
        move(16)
      }
      up(1)
      up(0)
    }
    rule.waitForIdle()
    assertEquals(4, b.ids.toSet().size)
    assertTrue(b.saves.size <= 1)
    if (b.isOpen) Espresso.pressBack()
    rule.waitForIdle()
    assertFalse(b.isOpen)
  }

  /** Panelin son karesi ile altından çıkan sayfa aynı görünmeli; fark, gözün yakaladığı bir sıçramadır. */
  @Test
  fun panelLiftsWithoutAVisibleJump() {
    val b = bench(3)
    b.open()
    val point = b.point(b.id(2))
    rule.mainClock.autoAdvance = false
    b.touch { down(point); up() }
    var last: Bitmap? = null
    var frames = 0
    while (b.isOpen) {
      assertTrue("kapanmıyor", frames++ < 200)
      if (frames > 20) last = rule.onRoot().captureToImage().asAndroidBitmap()
      rule.mainClock.advanceTimeByFrame()
    }
    val page = rule.onRoot().captureToImage().asAndroidBitmap()
    rule.mainClock.autoAdvance = true
    val difference = difference(last!!, page)
    assertTrue("ortalama fark $difference", difference < 1.5)
  }

  private fun difference(a: Bitmap, b: Bitmap): Double {
    var sum = 0L
    var count = 0
    for (y in 0 until a.height step 3) for (x in 0 until a.width step 3) {
      val p = a.getPixel(x, y)
      val q = b.getPixel(x, y)
      for (shift in listOf(0, 8, 16)) sum += abs((p shr shift and 255) - (q shr shift and 255))
      count += 3
    }
    return sum.toDouble() / count
  }

  /** Liste tepeye çarpıp esnerken yarıda kesilen bir dokunuş ekranı sonsuza dek çizdiriyordu. */
  @Test
  fun touchCutOffWhileHomeIsStretched_settles() {
    IdlingPolicies.setMasterPolicyTimeout(8, TimeUnit.SECONDS)
    val b = PagerBench(rule, 2, start = 1)
    b.touch { swipeRight() }
    rule.waitForIdle()
    b.touch {
      down(Offset(centerX, height * 0.6f))
      repeat(4) { moveBy(Offset(0f, -60f), 16) }
      repeat(20) { moveBy(Offset(0f, 90f), 16) }
      up()
      advanceEventTime(40)
      down(center)
      advanceEventTime(40)
      cancel()
    }
    rule.waitForIdle()
    rule.onNodeWithText("Ana ekran").assertIsDisplayed()
  }
}
