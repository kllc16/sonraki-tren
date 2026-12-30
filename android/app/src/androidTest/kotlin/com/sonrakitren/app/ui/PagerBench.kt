package com.sonrakitren.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.sonrakitren.app.schedule.Route
import com.sonrakitren.app.schedule.ordered
import com.sonrakitren.app.schedule.routeOf
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** Sayfaları, uygulamadaki kaydın yerine geçen basit bir listeyle kurar; kullanıcının verisine dokunmaz. */
class PagerBench(private val rule: ComposeContentTestRule, count: Int, start: Int = 1) {
  var routes by mutableStateOf((1..count).map(::route))
  var openRouteId by mutableStateOf<String?>(null)
  var homeClicks by mutableIntStateOf(0)
  var heightFraction by mutableFloatStateOf(1f)
  val saves = ArrayList<List<String>>()
  var settled: String? = null
  private val time = LocalDateTime.of(2026, 12, 25, 10, 0)

  init {
    rule.setContent {
      SignTheme {
        Box(Modifier.fillMaxWidth().fillMaxHeight(heightFraction)) {
          RoutePager(
            routes = routes,
            now = { time },
            initialRouteId = id(start),
            openRouteId = openRouteId,
            onRouteOpened = { openRouteId = null },
            onRouteSettled = { settled = it.id },
            onReorder = {
              saves += it
              routes = routes.ordered(it)
            },
          ) { scroll, _ ->
            Column(Modifier.fillMaxSize().background(Color.White).verticalScroll(scroll)) {
              Text("Ana ekran")
              Button({ homeClicks++ }) { Text("Düğme") }
              repeat(30) { Text("Satır $it", Modifier.height(60.dp)) }
            }
          }
        }
      }
    }
    rule.waitForIdle()
  }

  fun route(n: Int): Route = routeOf("Durak $n", "Yön$n", listOf(601 + n, 640, 700, 760))

  fun id(n: Int) = route(n).id

  val ids: List<String>
    get() = routes.map { it.id }

  val isOpen: Boolean
    get() = rule.onAllNodesWithTag("overview", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

  fun rootWidth(): Float = rule.onRoot().fetchSemanticsNode().boundsInRoot.width

  fun touch(block: TouchInjectionScope.() -> Unit) {
    rule.onRoot().performTouchInput(block)
  }

  fun pull(distance: Float, steps: Int = 12, stepMillis: Long = 16, hold: Boolean = false) = touch {
    down(Offset(centerX, height * 0.3f))
    repeat(steps) { moveBy(Offset(0f, distance / steps), stepMillis) }
    if (!hold) {
      // Hızı sıfırla: yalnızca gidilen yol karar versin.
      repeat(8) { moveBy(Offset.Zero, 16) }
      up()
    }
  }

  fun open() {
    pull(with(rule.density) { 400.dp.toPx() })
    rule.waitForIdle()
    assertTrue("panel açılmadı", isOpen)
  }

  fun card(id: String): SemanticsNodeInteraction = rule.onNodeWithTag("card:$id", useUnmergedTree = true)

  /** Kartın görünen kısmında bir nokta. */
  fun point(id: String): Offset = card(id).fetchSemanticsNode().boundsInRoot.let { Offset(it.center.x, it.top + it.width * 0.8f) }

  fun drag(from: Offset, to: Offset, steps: Int = 15, release: Boolean = true) = touch {
    down(from)
    advanceEventTime(700)
    repeat(steps) { moveTo(from + (to - from) * ((it + 1f) / steps), 16) }
    advanceEventTime(200)
    if (release) up()
  }

  fun swipeLeft() = touch {
    down(Offset(width * 0.85f, centerY))
    repeat(8) { moveBy(Offset(-width * 0.08f, 0f), 12) }
    up()
  }

  fun assertShowing(id: String) {
    rule.waitForIdle()
    assertTrue("panel kapanmadı", !isOpen)
    rule.onNodeWithText("${routes.first { it.id == id }.direction} yönü").assertIsDisplayed()
    val left = rule.onNodeWithText("${routes.first { it.id == id }.direction} yönü").fetchSemanticsNode().boundsInRoot.left
    assertEquals("sayfa yerinde değil", with(rule.density) { ContentStart.toPx() }, left, 4f)
  }
}
