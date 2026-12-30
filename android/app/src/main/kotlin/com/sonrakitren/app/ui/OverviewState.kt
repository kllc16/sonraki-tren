package com.sonrakitren.app.ui

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Ana ekranın kartı ve sayfası. Yön kimliklerinde "|" bulunduğu için onlarla karışmaz. */
const val HOME = "home"

/** Bu kadar açılmış panel açık sayılır; yayın gözle görünmeyen son kısmı dokunuşları bekletmez. */
private const val OPEN = 0.98f

/**
 * Bütün ekranları gösteren panelin durumu.
 *
 * [progress] 0 iken seçili ekran tam ekrandır, 1 iken bütün ekranlar kart olarak dizilidir. Bütün kartların yeri bu
 * değerden hesaplanır; böylece hareket parmağı izler ve her anında tutulup geri çevrilebilir.
 */
@Stable
class OverviewState(
  private val scope: CoroutineScope,
  private val density: Float,
  private val decay: DecayAnimationSpec<Float>,
  /** Alttaki sayfaları verilen ekrana getirir. */
  private val showPage: suspend (String) -> Unit,
  private val onReorder: (List<String>) -> Unit,
) {
  var isVisible by mutableStateOf(false)
    private set

  /** Kapanırken false: dokunuşlar şimdiden alttaki ekrana gider, kullanıcı hareketin bitmesini beklemez. */
  var isTouchable by mutableStateOf(false)
    private set

  private var openness by mutableFloatStateOf(0f)

  var progress: Float
    get() = openness
    private set(value) {
      openness = value
      if (value == 1f) pageOrder = order
    }

  var scroll by mutableFloatStateOf(0f)
    private set

  /** Yönlerin sırası; ana ekran kartı hep baştadır. */
  var order by mutableStateOf(emptyList<String>())
    private set

  var focusedId by mutableStateOf(HOME)
    private set

  /** En üstte çizilen kart. */
  var topId by mutableStateOf(HOME)
    private set

  var draggedId by mutableStateOf<String?>(null)
    private set

  var grid by mutableStateOf<OverviewGrid?>(null)
    private set

  /** Sürüklenen kart yer değiştirince çağrılır. */
  var onSlotChange: () -> Unit = {}

  val items: List<String>
    get() = listOf(HOME) + order

  private var finger by mutableStateOf(Offset.Zero)
  private var grab = Offset.Zero
  private var orderBeforeDrag = emptyList<String>()

  /** Sayfa ortada yakalanırsa ya da kapanırken hedef değişirse kartlar zıplamasın diye eriyen fark. */
  private var pageShift by mutableFloatStateOf(0f)

  /**
   * Kartların tam ekrana açılırken dizildiği sıra. [order] hareket sırasında değişse de bu, panel tam açılana kadar
   * aynı kalır; yoksa yarı yoldaki kartlar bir anda başka sayfanın yerine sıçrar.
   */
  private var pageOrder by mutableStateOf(emptyList<String>())

  private val cards = HashMap<String, CardMotion>()
  private var motion: Job? = null
  private var shiftMotion: Job? = null
  private var fling: Job? = null
  private var edgeScroll: Job? = null

  private enum class Pan { Progress, Scroll }

  private var pan: Pan? = null
  private var wasOpen = false

  // --- Dışarıdan gelen değişiklikler

  fun updateGrid(new: OverviewGrid) {
    if (new == grid) return
    if (draggedId != null) cancelDrag()
    stopFling()
    grid = new
    scroll = scroll.coerceIn(0f, new.maxScroll)
    snapCards()
  }

  fun updateRoutes(ids: List<String>) {
    if (!isVisible) {
      order = ids
      return
    }
    // Panel açıkken sırayı yalnızca panel değiştirir; kaydın geriden gelen eski sırası yeni sürüklemeyi bozmamalı.
    if (ids.toSet() == order.toSet()) return
    if (draggedId != null) cancelDrag()
    changeOrder(order.filter { it in ids } + ids.filter { it !in order })
    pageOrder = pageOrder + ids.filter { it !in pageOrder }
    cards.keys.retainAll(items.toSet())
    if (order.isEmpty()) return hide()
    if (focusedId !in items) {
      focusedId = order.first()
      // Kapanıyorsa alttaki sayfa artık yanlış; doğrusu gelene kadar panel kalkmasın.
      isTouchable = true
    }
    if (topId !in items) topId = focusedId
    settleCards()
  }

  // --- Açma ve kapama

  /** [position]: alttaki sayfaların o anki yeri; iki sayfanın arasında kesirli olur. */
  fun show(id: String, position: Float): Boolean {
    val grid = grid ?: return false
    if (order.isEmpty() || id !in items) return false
    if (isVisible) return true
    focusedId = id
    topId = id
    pageOrder = order
    progress = 0f
    scroll = grid.scrollToShow(items.indexOf(id))
    pageShift = (pageOf(id) - position) * grid.pageStride
    meltShift()
    snapCards()
    isVisible = true
    isTouchable = true
    return true
  }

  fun open() = animateTo(open = true, velocity = 0f)

  /** Paneli [id] ekranını büyüterek kapatır. */
  fun close(id: String = focusedId) = close(id, 0f)

  private fun close(id: String, velocity: Float) {
    if (!isVisible) return
    if (draggedId != null) cancelDrag()
    stopFling()
    val target = if (id in items) id else focusedId
    grid?.let { grid ->
      // Hedef değişince tam ekran düzeni kayar; kartlar oldukları yerden devam etsin.
      pageShift += (1f - progress) * (pageOf(target) - pageOf(focusedId)) * grid.pageStride
      meltShift()
    }
    focusedId = target
    topId = target
    animateTo(open = false, velocity)
  }

  private fun animateTo(open: Boolean, velocity: Float) {
    if (!isVisible) return
    motion?.cancel()
    // Kapanırken de seçilen sayfa alta gelene kadar dokunuşlar panelde kalır; yoksa eski sayfaya giderler.
    isTouchable = true
    motion =
      scope.launch {
        val id = focusedId
        val page =
          if (open) null
          else
            launch {
              showPage(id)
              if (focusedId == id) isTouchable = false
            }
        animate(progress, if (open) 1f else 0f, velocity.coerceIn(-MAX_SPEED, MAX_SPEED), spring(Spring.DampingRatioNoBouncy, SOFTNESS, 0.0005f)) { value, _ ->
          progress = value.coerceIn(0f, 1f)
        }
        if (page != null) {
          page.join()
          // Araya başka bir kaydırma girdiyse ya da seçilen yön bu sırada silindiyse panel yanlış ekranın üstünden kalkmasın.
          if (page.isCancelled || focusedId != id) launch { showPage(focusedId) }.join()
          hide()
        }
      }
  }

  /** Kapanma hareketinin kalanını atlar. */
  fun finishClosing() {
    if (isVisible && !isTouchable) {
      motion?.cancel()
      hide()
    }
  }

  private fun hide() {
    motion?.cancel()
    shiftMotion?.cancel()
    stopFling()
    edgeScroll?.cancel()
    draggedId = null
    pan = null
    progress = 0f
    pageShift = 0f
    isTouchable = false
    isVisible = false
  }

  private fun meltShift() {
    shiftMotion?.cancel()
    if (pageShift == 0f) return
    shiftMotion = scope.launch { animate(pageShift, 0f, animationSpec = spring(stiffness = Spring.StiffnessMedium, visibilityThreshold = 0.5f)) { value, _ -> pageShift = value } }
  }

  // --- Çekme ve kaydırma

  /** Tam ekran bir sayfa aşağı çekilirken. */
  fun pull(dy: Float) {
    if (!isVisible || draggedId != null) return
    // İkinci bir parmak listeyi kaydırıyor olabilir; çekme önceliklidir.
    if (pan != Pan.Progress) startPan(Pan.Progress)
    addProgress(dy)
  }

  /** Panelin içinde dikey hareket: kartları kaydırır, kaydıracak yer yoksa yukarı itince paneli kapatır. */
  fun pan(dy: Float) {
    val grid = grid ?: return
    if (!isVisible || draggedId != null) return
    if (pan == null) startPan(if (progress < OPEN || (scroll >= grid.maxScroll && dy < 0)) Pan.Progress else Pan.Scroll)
    if (pan == Pan.Progress) addProgress(dy) else scroll = (scroll - dy).coerceIn(0f, grid.maxScroll)
  }

  private fun startPan(kind: Pan) {
    pan = kind
    stopFling()
    if (kind == Pan.Progress) {
      motion?.cancel()
      isTouchable = true
      wasOpen = progress >= OPEN
    }
  }

  private fun addProgress(dy: Float) {
    progress = (progress + dy / (PULL_DISTANCE_DP * density)).coerceIn(0f, 1f)
  }

  /** Parmak kalktı ya da hareket yarıda kesildi. Panel hiçbir zaman yarı açık kalmaz. */
  fun release(velocity: Float) {
    val grid = grid ?: return
    if (!isVisible) return
    val stranded = draggedId == null && progress != 1f && motion?.isActive != true
    val kind = pan ?: if (stranded) Pan.Progress else return
    pan = null
    when (kind) {
      Pan.Progress -> {
        val speed = velocity / (PULL_DISTANCE_DP * density)
        if (opensOnRelease(progress, velocity / density, wasOpen)) animateTo(open = true, speed) else close(focusedId, speed)
      }
      Pan.Scroll -> {
        finishOpening()
        fling =
          scope.launch {
            AnimationState(scroll, -velocity).animateDecay(decay) {
              scroll = value.coerceIn(0f, grid.maxScroll)
              if (value != scroll) cancelAnimation()
            }
          }
      }
    }
  }

  /** Açılmanın son anında araya giren hareket paneli %98'de bırakmasın. */
  private fun finishOpening() {
    if (progress != 1f && motion?.isActive != true) animateTo(open = true, velocity = 0f)
  }

  val isPanning: Boolean
    get() = pan != null

  /** Kayan listeyi durdurur; durdurulacak bir şey varsa true döner. */
  fun stopFling(): Boolean {
    val running = fling?.isActive == true
    fling?.cancel()
    return running
  }

  fun scrollBy(delta: Float) {
    stopFling()
    scroll = (scroll + delta).coerceIn(0f, grid?.maxScroll ?: 0f)
  }

  // --- Sürükleyerek sıralama

  fun lift(point: Offset): Boolean {
    if (!isTouchable || progress < OPEN || draggedId != null) return false
    val id = cardAt(point)?.takeIf { it != HOME } ?: return false
    stopFling()
    pan = null
    orderBeforeDrag = order
    finger = point
    grab = point - (card(id).offset - Offset(0f, scroll))
    card(id).stop()
    draggedId = id
    topId = id
    finishOpening()
    return true
  }

  fun dragTo(point: Offset) {
    if (draggedId == null) return
    finger = point
    updateSlot()
    scrollAtEdges()
  }

  fun drop() {
    val id = draggedId ?: return
    release(id)
    if (order != orderBeforeDrag) onReorder(order)
  }

  /** Sistem dokunuşu kestiyse sıra eski haline döner. */
  fun cancelDrag() {
    val id = draggedId ?: return
    changeOrder(orderBeforeDrag.filter { it in order })
    release(id)
  }

  private fun release(id: String) {
    edgeScroll?.cancel()
    card(id).snapTo(draggedTopLeft())
    draggedId = null
    settleCards()
  }

  /** Sürükleyemeyenler için: ekran okuyucunun öne ve geriye taşıma işlemleri. */
  fun move(id: String, by: Int): Boolean {
    val from = order.indexOf(id)
    val to = from + by
    if (from < 0 || to !in order.indices || draggedId != null) return false
    changeOrder(order.withMoved(from, to))
    settleCards()
    onReorder(order)
    return true
  }

  private fun changeOrder(new: List<String>) {
    order = new
    if (progress == 1f) pageOrder = new
  }

  private fun draggedTopLeft() = finger - grab + Offset(0f, scroll)

  private fun updateSlot() {
    val grid = grid ?: return
    val from = order.indexOf(draggedId)
    if (from < 0 || grid.count != items.size) return
    val to = grid.slotFor(draggedTopLeft(), from + 1) - 1
    if (to == from) return
    changeOrder(order.withMoved(from, to))
    settleCards()
    onSlotChange()
  }

  /** Kart ekranın üst ya da alt kenarına götürülünce liste o yöne akar. */
  private fun scrollAtEdges() {
    if (edgeScroll?.isActive == true || edgeSpeed() == 0f) return
    edgeScroll =
      scope.launch {
        var previous = withFrameNanos { it }
        while (draggedId != null) {
          val now = withFrameNanos { it }
          val max = grid?.maxScroll ?: break
          val next = (scroll + edgeSpeed() * (now - previous) / 1e9f).coerceIn(0f, max)
          previous = now
          if (next == scroll) break
          scroll = next
          updateSlot()
        }
      }
  }

  private fun edgeSpeed(): Float {
    val height = grid?.screen?.height ?: return 0f
    val zone = EDGE_DP * density
    val depth =
      when {
        finger.y < zone -> (finger.y - zone) / zone
        finger.y > height - zone -> (finger.y - height + zone) / zone
        else -> 0f
      }
    return depth.coerceIn(-1f, 1f) * EDGE_SPEED_DP * density
  }

  // --- Kartların yeri

  private fun pageOf(id: String): Int {
    if (id == HOME) return 0
    val page = pageOrder.indexOf(id)
    return if (page >= 0) page + 1 else order.indexOf(id) + 1
  }

  private fun card(id: String) = cards.getOrPut(id) { CardMotion(scope, grid?.slot(items.indexOf(id).coerceAtLeast(0)) ?: Offset.Zero) }

  private fun snapCards() {
    val grid = grid ?: return
    items.forEachIndexed { index, id -> card(id).snapTo(grid.slot(index)) }
  }

  private fun settleCards() {
    val grid = grid ?: return
    items.forEachIndexed { index, id -> if (id != draggedId) card(id).moveTo(grid.slot(index)) }
  }

  /** Kartın ekrandaki yeri. */
  fun rectOf(id: String): Rect {
    val grid = grid ?: return Rect.Zero
    val topLeft = if (id == draggedId) finger - grab else card(id).offset - Offset(0f, scroll)
    val page = Rect(Offset((pageOf(id) - pageOf(focusedId)) * grid.pageStride, 0f), grid.screen)
    return lerpRect(page, Rect(topLeft, grid.card), progress).translate(pageShift, 0f)
  }

  fun cardAt(point: Offset): String? =
    (listOf(topId) + items).firstOrNull { it in items && rectOf(it).contains(point) }

  /** Kartın altındaki yazıya ya da durağa dokunmak da o kartı seçer. */
  fun labelAt(point: Offset): String? = grid?.let { grid -> items.firstOrNull { rectOf(it).run { point.x in left..right && point.y in bottom..bottom + grid.label } } }

  /** Ekranda görünen ya da birazdan görünecek kartlar; diğerleri boşuna çizilmez. */
  fun nearbyItems(): List<String> {
    val grid = grid ?: return emptyList()
    return items.filterIndexed { index, id -> id == focusedId || id == draggedId || id == topId || grid.isNearView(index, scroll) }
  }

  companion object {
    /** Paneli tam açmak için parmağın gideceği yol. */
    const val PULL_DISTANCE_DP = 320f

    /** Bıraktıktan sonraki yay: yumuşak başlar, sekmeden durur; yaklaşık yarım saniye sürer. */
    private const val SOFTNESS = 170f

    /** Sert bir savurma paneli bir anda açmasın; hareket gözle izlenebilsin. Saniyede kaç kez açılıp kapanacağı. */
    private const val MAX_SPEED = 3f
    private const val EDGE_DP = 96f
    private const val EDGE_SPEED_DP = 700f
  }
}

/** Tek kartın, düzendeki yerine yayla gidişi. Yarıda yeni bir yer verilirse hızını koruyarak döner. */
private class CardMotion(private val scope: CoroutineScope, initial: Offset) {
  var offset by mutableStateOf(initial)
    private set

  private var target = initial
  private var velocity = Offset.Zero
  private var job: Job? = null

  fun stop() {
    job?.cancel()
    velocity = Offset.Zero
  }

  fun snapTo(position: Offset) {
    stop()
    offset = position
    target = position
  }

  fun moveTo(position: Offset) {
    if (target == position && (offset == position || job?.isActive == true)) return
    target = position
    job?.cancel()
    job =
      scope.launch {
        val motion = spring(0.82f, 420f, Offset(0.5f, 0.5f))
        animate(Offset.VectorConverter, offset, position, velocity, motion) { value, speed ->
          offset = value
          velocity = speed
        }
        velocity = Offset.Zero
      }
  }
}
