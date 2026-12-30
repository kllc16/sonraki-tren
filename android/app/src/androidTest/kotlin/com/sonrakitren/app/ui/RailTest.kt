package com.sonrakitren.app.ui

import com.sonrakitren.app.schedule.routeOf
import com.sonrakitren.app.schedule.Route
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.sonrakitren.app.schedule.Board
import com.sonrakitren.app.schedule.Days
import com.sonrakitren.app.schedule.Departure
import com.sonrakitren.app.schedule.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Hat tasarımının kendi parçaları: ayar sürgüsü ve tren satırları. */
class RailTest {
  @get:Rule val rule = createComposeRule()

  private var minutes by mutableIntStateOf(10)
  private val pager = PagerState { 2 }

  private fun showSlider(range: IntRange = 1..60, isAllowed: (Int) -> Boolean = { it in range }) =
    rule.setContent {
      SignTheme {
        HorizontalPager(pager) { page ->
          Box(Modifier.fillMaxSize()) { if (page == 0) MinuteRow("Bildirim", "Süreyi", minutes, range, isAllowed = isAllowed) { minutes += it } }
        }
      }
    }

  /** Sürgü, − ile + düğmelerinin arasındadır. */
  private fun slideFrom(fraction: Float, by: Float) {
    val left = rule.onNodeWithContentDescription("Süreyi azalt").fetchSemanticsNode().boundsInRoot
    val right = rule.onNodeWithContentDescription("Süreyi artır").fetchSemanticsNode().boundsInRoot
    val pad = with(rule.density) { 21.dp.toPx() }
    val from = left.right + pad + (right.left - left.right - 2 * pad) * fraction
    rule.onRoot().performTouchInput {
      down(Offset(from, left.center.y))
      repeat(12) { moveBy(Offset(by / 12, 0f), 16) }
      up()
    }
    rule.waitForIdle()
  }

  @Test
  fun draggingTheRing_changesMinutes() {
    showSlider()
    slideFrom(9f / 59, by = 300f)
    assertTrue("sürgü kaymadı: $minutes", minutes > 20)
    assertEquals(0, pager.currentPage)
  }

  @Test
  fun swipingOverTheTrack_changesPageNotMinutes() {
    showSlider()
    slideFrom(0.9f, by = -700f)
    assertEquals(10, minutes)
    assertEquals(1, pager.currentPage)
  }

  @Test
  fun ringStopsAtTheLastAllowedMinute() {
    showSlider { it in 1..60 && it > 4 }
    slideFrom(9f / 59, by = -600f)
    assertEquals(5, minutes)
    rule.onNodeWithContentDescription("Süreyi azalt").performClick()
    assertEquals(5, minutes)
    rule.onNodeWithContentDescription("Süreyi artır").performClick()
    assertEquals(6, minutes)
  }

  private val board =
    Board.Countdown(Departure("12:39", 13), listOf(Departure("12:54", 28), Departure("13:09", 43)), Days.All, Phase.Relaxed, isLastOfDay = false)

  @Test
  fun wholeTrainRow_setsTheBell() {
    var rung: Departure? = null
    rule.setContent { SignTheme { RouteScreen("Havadurağı", "Sincan", board, { 0.4f }, bell = { Bell.Off }, onBell = { rung = it }) } }
    val row = rule.onNodeWithContentDescription("Sonra 12:54, 28 dk. 12:54 treni kalkmadan haber ver")
    row.assertIsOff()
    row.performTouchInput { down(Offset(20f, height / 2f)); up() }
    assertEquals("12:54", rung?.time)
  }

  @Test
  fun wideWindow_showsNumberAndTrains() {
    rule.setContent { SignTheme { Box(Modifier.size(400.dp, 330.dp)) { RouteScreen("Havadurağı", "Sincan", board, { 0.4f }, bell = { Bell.Off }) } } }
    rule.onNodeWithText("Sincan yönü").assertIsDisplayed()
    rule.onNodeWithContentDescription("13 dakika kaldı, 12:39 treni").assertIsDisplayed()
    rule.onNodeWithContentDescription("Sonra 13:09, 43 dk. 13:09 treni kalkmadan haber ver").assertIsDisplayed()
    SystemClock.sleep(1500)
  }

  /** Listenin dibinde eksik söyleyen düğme, boş kutuya götürmeli; susarsa kullanıcı ne yapacağını bilemez. */
  @Test
  fun missingName_buttonLeadsToTheField() {
    var saved: Route? = null
    val route = routeOf("Durak", "Sincan", (0..72).map { 370 + it * 14 })
    rule.setContent { SignTheme { EditScreen(route, emptyList(), { saved = it }, {}, {}) } }
    rule.onNode(hasSetTextAction() and hasText("Durak", substring = true)).performTextClearance()
    repeat(4) { rule.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() } }
    rule.onNodeWithText("Durak adını yaz").performClick()
    rule.waitForIdle()
    rule.onNode(isFocused() and hasSetTextAction()).assertIsDisplayed().performTextInput("Ankara")
    rule.onNodeWithText("Kaydet").performClick()
    assertEquals("Ankara", saved?.station)
  }
}
