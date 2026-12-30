package com.sonrakitren.app.ui

import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.espresso.IdlingPolicies
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Gelişigüzel gerçek dokunuşlar: çekme, dokunma, basılı tutup sürükleme, yana kaydırma, yarıda kesme.
 * Başka tohumlar: `am instrument -e seed 100 -e gestures 200 …`
 */
class OverviewFuzzTest {
  @get:Rule val rule = createComposeRule()

  private fun argument(name: String, default: Int) =
    InstrumentationRegistry.getArguments().getString(name)?.toInt() ?: default

  @Test fun twoRoutes() = run(2, argument("seed", 1))

  @Test fun sevenRoutes() = run(7, argument("seed", 1) + 1000)

  @Test fun fifteenRoutes() = run(15, argument("seed", 1) + 2000)

  private fun run(count: Int, seed: Int) {
    // Bitmeyen bir canlandırma testi dakikalarca bekletmesin; son hareketlerle birlikte düşsün.
    IdlingPolicies.setMasterPolicyTimeout(8, TimeUnit.SECONDS)
    val b = PagerBench(rule, count)
    val random = Random(seed)
    val all = b.ids.sorted()
    val log = ArrayList<String>()
    try {
      repeat(argument("gestures", 80)) {
        Log.i("fuzz", "$it: ${log.takeLast(4)}")
        // Hareketlerin bir kısmı öncekinin bitmesini beklemeden, aynı akışta peş peşe gelir.
        b.touch {
          repeat(if (random.nextBoolean()) 1 else random.nextInt(2, 5)) {
            gesture(random, log)
            advanceEventTime(random.nextLong(10, 250))
          }
        }
        check(b, all)
      }
      rule.waitForIdle()
      check(b, all)
      // Ne olursa olsun her ekran hâlâ açılabilmeli.
      for (id in b.ids.take(3)) {
        b.openRouteId = id
        b.assertShowing(id)
        assertEquals(id, b.settled)
      }
    } catch (e: Throwable) {
      throw AssertionError("tohum $seed, son hareketler: ${log.takeLast(8)}", e)
    }
  }

  private fun TouchInjectionScope.gesture(random: Random, log: MutableList<String>) {
    fun point() = Offset(random.nextFloat() * (width - 1), random.nextFloat() * (height - 1))
    val from = point()
    val kind = random.nextInt(6)
    log += listOf("çek", "dokun", "sürükle", "yana", "gez", "iki parmak")[kind] + " $from"
    down(from)
    when (kind) {
      0 -> repeat(10) { moveBy(Offset(0f, height * (random.nextFloat() * 0.08f - 0.015f)), 12) }
      1 -> advanceEventTime(40)
      2 -> {
        advanceEventTime(650)
        val to = point()
        repeat(20) { moveTo(from + (to - from) * ((it + 1) / 20f), 16) }
        advanceEventTime(random.nextLong(0, 600))
      }
      3 -> (if (random.nextBoolean()) 1 else -1).let { way -> repeat(8) { moveBy(Offset(way * width * 0.07f, 4f), 12) } }
      4 -> repeat(12) { moveTo(point(), 16) }
      5 -> {
        down(1, point())
        repeat(10) {
          updatePointerTo(0, point())
          updatePointerBy(1, Offset(0f, 30f))
          move(16)
        }
        if (random.nextInt(4) != 0) up(1)
      }
    }
    if (random.nextInt(6) == 0) cancel().also { log += "kes" } else for (finger in 0..1) if (currentPosition(finger) != null) up(finger)
  }

  private fun check(b: PagerBench, all: List<String>) {
    rule.waitForIdle()
    assertEquals("yön kayboldu", all, b.ids.sorted())
    for (order in b.saves) assertEquals("eksik sıra kaydedildi", all, order.sorted())
    if (b.isOpen) {
      // Tam açık panelde ilk satırdaki kartlar yan yana ve aynı boydadır; yarım kalmış bir hareket bunu bozar.
      val cards = b.ids.mapNotNull { id -> runCatching { b.card(id).fetchSemanticsNode().layoutInfo.coordinates }.getOrNull() }
      assertTrue("kart yok", cards.isNotEmpty())
      val widths = cards.map { c -> c.localToRootWidth() }
      // Üç sütun; kenarlarda 30, aralarda 14 dp boşluk.
      val full = (b.rootWidth() - 88 * rule.density.density) / 3
      for (width in widths) assertEquals("kart yarım boyda", full, width, 1f)
    }
  }

  private fun androidx.compose.ui.layout.LayoutCoordinates.localToRootWidth(): Float =
    localToRootOf(Offset(size.width.toFloat(), 0f)).x - localToRootOf(Offset.Zero).x

  private fun androidx.compose.ui.layout.LayoutCoordinates.localToRootOf(point: Offset): Offset {
    var root = this
    while (true) root = root.parentLayoutCoordinates ?: break
    return root.localPositionOf(this, point)
  }
}
