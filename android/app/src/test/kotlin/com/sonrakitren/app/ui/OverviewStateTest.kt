package com.sonrakitren.app.ui

import androidx.compose.animation.core.exponentialDecay
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Panelin hareketini ekran olmadan, kareleri elle ilerleterek dener. */
class OverviewStateTest {
  private class Bench(routes: Int, val size: Size = Size(1440f, 3088f)) {
    private val queue = ArrayDeque<Runnable>()
    private val dispatcher =
      object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
          queue.addLast(block)
        }
      }
    private val clock = BroadcastFrameClock()
    private var failure: Throwable? = null
    private val handler = kotlinx.coroutines.CoroutineExceptionHandler { _, e -> failure = e }
    private var time = 0L

    /** Uygulamadaki kayıt: panelin bildirdiği sırayı alır, birkaç kare sonra geri yollar. */
    var saved = (1..routes).map { "r$it" }
    var saves = 0
    /** Alttaki sayfaların gösterdiği ekran. */
    var page = "r1"
    var ticks = 0

    val state =
      OverviewState(
        CoroutineScope(Job() + dispatcher + clock + handler),
        density = 3.5f,
        exponentialDecay(),
        showPage = { page = it },
        onReorder = {
          assertEquals("sıra bir yönü kaybetti ya da çoğalttı", saved.sorted(), it.sorted())
          saved = it
          saves++
        },
      )

    init {
      state.onSlotChange = { ticks++ }
      state.updateGrid(gridFor(size))
      state.updateRoutes(saved)
    }

    fun gridFor(size: Size) = OverviewGrid(size, saved.size + 1, 3, pageGap = 70f, gap = 50f, edge = 105f, stop = 70f, label = 308f, top = 280f, bottom = 84f)

    fun drain() {
      while (queue.isNotEmpty()) queue.removeFirst().run()
      failure?.let { throw AssertionError("Hareket çöktü", it) }
    }

    fun frames(count: Int, each: () -> Unit = {}) =
      repeat(count) {
        drain()
        time += 8_333_333L
        clock.sendFrame(time)
        drain()
        each()
      }

    fun openFully(): OverviewState {
      state.show(page, (saved.indexOf(page) + 1).toFloat())
      state.open()
      frames(200)
      return state
    }

    fun centerOf(id: String) = state.rectOf(id).center

    fun slotRect(index: Int) = Rect(state.grid!!.slot(index) - Offset(0f, state.scroll), state.grid!!.card)

    fun assertAtRest(note: String = "") {
      assertFalse("$note yarım hareket", state.isPanning)
      assertNull("$note havada kart", state.draggedId)
      if (state.isVisible) {
        assertEquals("$note yarı açık", 1f, state.progress, 0f)
        assertTrue("$note dokunulmuyor", state.isTouchable)
        state.items.forEachIndexed { index, id -> assertClose("$note $id yerinde değil", slotRect(index), state.rectOf(id), 1f) }
      } else {
        assertEquals(note, 0f, state.progress, 0f)
      }
      assertEquals("$note kayıt panelden farklı", saved, state.order)
    }
  }

  private companion object {
    fun assertClose(note: String, expected: Rect, actual: Rect, tolerance: Float) {
      val off = maxOf(abs(expected.left - actual.left), abs(expected.top - actual.top), abs(expected.right - actual.right), abs(expected.bottom - actual.bottom))
      assertTrue("$note: beklenen $expected, bulunan $actual", off <= tolerance)
    }
  }

  @Test
  fun opening_startsExactlyFromTheFullScreen() {
    val b = Bench(4)
    b.state.show("r1", 1f)
    assertEquals(Rect(Offset.Zero, b.size), b.state.rectOf("r1"))
    assertEquals(1440f + 70f, b.state.rectOf("r2").left, 0f)
    b.state.open()
    b.frames(200)
    b.assertAtRest()
  }

  @Test
  fun openingBetweenTwoPages_startsWhereThePagesAre() {
    val b = Bench(4)
    b.state.show("r2", position = 1.6f)
    assertEquals(0.4f * 1510f, b.state.rectOf("r2").left, 0.5f)
    b.state.open()
    b.frames(200)
    b.assertAtRest()
  }

  @Test
  fun pull_tracksTheFingerAndSettles() {
    val b = Bench(3)
    b.state.show("r1", 1f)
    b.state.pull(0.5f * 320 * 3.5f)
    assertEquals(0.5f, b.state.progress, 0.001f)
    b.state.pull(-0.3f * 320 * 3.5f)
    assertEquals(0.2f, b.state.progress, 0.001f)
    b.state.release(0f)
    b.frames(200)
    assertFalse(b.state.isVisible)
    assertEquals("r1", b.page)
  }

  @Test
  fun closing_showsTheChosenPageBeforeThePanelLifts() {
    val b = Bench(5)
    val state = b.openFully()
    state.close("r4")
    var last = state.rectOf("r4")
    b.frames(200) {
      if (state.isVisible) {
        assertEquals("r4", b.page)
        last = state.rectOf("r4")
      }
    }
    assertFalse(state.isVisible)
    // Panel kalkarken son kare tam ekranla aynı olmalı; fark, gözün göreceği bir sıçrama olur.
    assertClose("son kare", Rect(Offset.Zero, b.size), last, 3f)
  }

  @Test
  fun closing_canBeCaughtAndReversed() {
    val b = Bench(3)
    val state = b.openFully()
    state.close("r2")
    b.frames(12)
    assertTrue(state.progress in 0.05f..0.95f)
    val before = state.progress
    state.pull(1f)
    assertEquals(before, state.progress, 0.01f)
    b.frames(30)
    assertEquals("parmak tutarken kendi kendine hareket etti", before, state.progress, 0.01f)
    state.pull(2000f)
    state.release(0f)
    b.frames(200)
    b.assertAtRest()
    assertTrue(state.isVisible)
    assertEquals("r2", state.focusedId)
  }

  @Test
  fun dragging_opensAGapAndSavesOnce() {
    val b = Bench(5)
    val state = b.openFully()
    assertTrue(state.lift(b.centerOf("r5")))
    for (step in 1..20) {
      state.dragTo(lerpOffset(b.centerOf("r5"), b.slotRect(1).center, step / 20f))
      b.frames(1)
    }
    assertEquals(listOf("r5", "r1", "r2", "r3", "r4"), state.order)
    assertEquals("bırakmadan kaydetti", 0, b.saves)
    b.frames(100)
    assertClose("r1 kenara çekilmedi", b.slotRect(2), state.rectOf("r1"), 1f)
    state.drop()
    b.frames(100)
    assertEquals(1, b.saves)
    b.assertAtRest()
    state.close("r5")
    b.frames(200)
    assertEquals("r5", b.page)
  }

  @Test
  fun droppingInPlace_savesNothing() {
    val b = Bench(3)
    val state = b.openFully()
    state.lift(b.centerOf("r2"))
    state.dragTo(b.centerOf("r2") + Offset(40f, 30f))
    state.drop()
    b.frames(100)
    assertEquals(0, b.saves)
    b.assertAtRest()
  }

  @Test
  fun interruptedDrag_restoresTheOldOrder() {
    val b = Bench(5)
    val state = b.openFully()
    state.lift(b.centerOf("r1"))
    state.dragTo(b.slotRect(5).center)
    assertEquals("r1", state.order.last())
    state.cancelDrag()
    b.frames(100)
    assertEquals(0, b.saves)
    b.assertAtRest()
  }

  @Test
  fun homeCard_staysFirst() {
    val b = Bench(3)
    val state = b.openFully()
    assertFalse(state.lift(b.centerOf(HOME)))
    state.lift(b.centerOf("r3"))
    state.dragTo(b.slotRect(0).center)
    assertEquals(listOf(HOME, "r3", "r1", "r2"), state.items)
    state.drop()
    b.frames(100)
    b.assertAtRest()
  }

  @Test
  fun draggingToTheEdge_scrollsThroughALongList() {
    val b = Bench(30)
    val state = b.openFully()
    assertEquals(0f, state.scroll, 0f)
    state.lift(b.centerOf("r1"))
    state.dragTo(Offset(400f, 3060f))
    b.frames(2000)
    assertEquals(state.grid!!.maxScroll, state.scroll, 0.5f)
    assertTrue("sona gelmedi: ${state.order.indexOf("r1")}", state.order.indexOf("r1") >= 28)
    state.dragTo(Offset(400f, 20f))
    b.frames(2000)
    assertEquals(0f, state.scroll, 0.5f)
    assertEquals("r1", state.order.first())
    state.drop()
    b.frames(200)
    b.assertAtRest()
  }

  @Test
  fun longList_scrollsAndOnlyClosesFromItsEnd() {
    val b = Bench(20)
    val state = b.openFully()
    state.pan(-300f)
    state.release(-3000f)
    b.frames(400)
    assertTrue(state.isVisible)
    assertTrue(state.scroll > 300f)
    state.scrollBy(1e6f)
    state.pan(-700f)
    assertTrue(state.progress < 0.5f)
    state.release(0f)
    b.frames(200)
    assertFalse(state.isVisible)
  }

  @Test
  fun routeDeletedWhileDragged_isHandled() {
    val b = Bench(4)
    val state = b.openFully()
    state.lift(b.centerOf("r2"))
    state.dragTo(b.slotRect(3).center)
    b.saved = listOf("r1", "r3", "r4")
    state.updateRoutes(b.saved)
    state.updateGrid(b.gridFor(b.size))
    state.drop()
    b.frames(200)
    b.assertAtRest()
    b.saved = emptyList()
    state.updateRoutes(b.saved)
    assertFalse(state.isVisible)
  }

  @Test
  fun routeDeletedWhileClosing_landsOnTheRightPage() {
    val b = Bench(4)
    val state = b.openFully()
    state.close("r3")
    b.frames(5)
    b.saved = listOf("r1", "r2", "r4")
    state.updateGrid(b.gridFor(b.size))
    state.updateRoutes(b.saved)
    state.finishClosing()
    b.frames(200)
    assertFalse(state.isVisible)
    assertEquals("r1", state.focusedId)
    assertEquals("r1", b.page)
  }

  @Test
  fun emptyList_doesNotOpen() {
    val b = Bench(0)
    assertFalse(b.state.show(HOME, 0f))
    b.state.pull(500f)
    b.state.release(5000f)
    b.state.open()
    b.frames(50)
    assertFalse(b.state.isVisible)
  }

  @Test
  fun screenReaderMoves_workWithoutDragging() {
    val b = Bench(3)
    val state = b.openFully()
    assertTrue(state.move("r3", -1))
    assertTrue(state.move("r3", -1))
    assertFalse(state.move("r3", -1))
    assertFalse(state.move("yok", 1))
    b.frames(200)
    assertEquals(listOf("r3", "r1", "r2"), b.saved)
    b.assertAtRest()
  }

  /**
   * Rastgele parmak hareketleri. Her adımda: hiçbir yön kaybolmaz, değerler sınırda kalır ve parmağın taşımadığı
   * hiçbir kart bir anda yer değiştirmez. Parmak kalkınca panel ya tam açık ya tam kapalı durur.
   */
  @Test
  fun thousandsOfRandomGestures_neverBreakThePanel() {
    repeat(3000) { seed ->
      val random = Random(seed)
      val b = Bench(random.nextInt(1, 14))
      val log = ArrayList<String>()
      try {
        repeat(60) { step(b, random, log) }
        // Bütün parmaklar kalkar.
        if (b.state.draggedId != null) b.state.drop()
        b.state.release(0f)
        b.state.updateRoutes(b.saved)
        b.frames(700)
        b.assertAtRest()
        if (!b.state.isVisible && b.state.focusedId in b.state.items && "aç" in log) assertEquals(b.state.focusedId, b.page)
      } catch (e: Throwable) {
        throw AssertionError("tohum $seed, son adımlar: ${log.takeLast(30)}", e)
      }
    }
  }

  private fun step(b: Bench, random: Random, log: MutableList<String>) {
    val state = b.state
    fun point() = Offset(random.nextFloat() * b.size.width, random.nextFloat() * b.size.height)

    /** [action] kendi başına hiçbir kartı ekranda oynatmamalı; hareket ancak karelerle ilerler. */
    fun smooth(name: String, action: () -> Unit) {
      log += name
      val before = if (state.isVisible) state.items.associateWith(state::rectOf) else emptyMap()
      action()
      if (state.isVisible) for ((id, rect) in before) if (id in state.items) assertClose("$name sırasında $id zıpladı", rect, state.rectOf(id), 1.5f)
    }

    when (random.nextInt(16)) {
      0, 1 -> if (!state.isVisible) {
        log += "aç"
        val page = random.nextInt(state.items.size)
        b.page = if (page == 0) HOME else state.order[page - 1]
        state.show(b.page, page + random.nextFloat() * 0.8f - 0.4f)
        if (random.nextBoolean()) state.open()
      }
      2, 3 -> { log += "çek"; state.pull(random.nextFloat() * 900f - 300f) }
      4, 5 -> { log += "kaydır"; state.pan(random.nextFloat() * 1200f - 600f) }
      6 -> smooth("bırak") { state.release(random.nextFloat() * 8000f - 4000f) }
      7, 8 -> smooth("kaldır") { state.lift(point()) }
      9, 10 -> { log += "sürükle"; state.dragTo(point()) }
      11 -> smooth("koy") { state.drop() }
      12 -> smooth("kes") { state.cancelDrag() }
      13 -> smooth("kapat") { state.close(if (random.nextBoolean()) state.cardAt(point()) ?: state.focusedId else state.items.random(random)) }
      14 -> smooth("taşı") { state.move(state.items.random(random), random.nextInt(-1, 2).let { if (it == 0) 1 else it }) }
      15 -> when (random.nextInt(4)) {
        0 -> { log += "yön eklendi"; if (state.draggedId == null) { b.saved = b.saved + "y${random.nextInt(1_000_000)}"; state.updateGrid(b.gridFor(b.size)); state.updateRoutes(b.saved) } }
        1 -> { log += "yön silindi"; if (state.draggedId == null && b.saved.size > 1) { b.saved = b.saved - b.saved.random(random); state.updateGrid(b.gridFor(b.size)); state.updateRoutes(b.saved) } }
        2 -> smooth("eski sıra geldi") { state.updateRoutes(b.saved.shuffled(random).let { if (state.isVisible) it else b.saved }) }
        3 -> { log += "alttaki sayfaya dokundu"; state.finishClosing() }
      }
    }
    b.frames(random.nextInt(0, 25)) { check(b) }
    check(b)
  }

  private fun check(b: Bench) {
    val state = b.state
    assertTrue("açıklık ${state.progress}", state.progress in 0f..1f)
    assertTrue("kaydırma ${state.scroll}", state.scroll in 0f..state.grid!!.maxScroll)
    assertEquals("yön kayboldu ya da çoğaldı", b.saved.sorted(), state.order.sorted())
    if (state.isVisible) {
      assertTrue(state.focusedId in state.items && state.topId in state.items)
      assertTrue(state.draggedId == null || state.draggedId in state.order)
      for (id in state.items) state.rectOf(id).let { assertTrue("$id bozuk yer $it", it.width.isFinite() && it.left.isFinite() && it.width > 0) }
    }
  }

  private fun lerpOffset(a: Offset, b: Offset, t: Float) = a + (b - a) * t
}
