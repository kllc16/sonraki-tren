package com.sonrakitren.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.max
import kotlin.math.min

/** Kartın boyunun enine oranı: dakika ve kalkış saati görünür, alttaki sonraki seferler kesilir. */
private const val CARD_ASPECT = 1.75f

/**
 * Bütün ekranların küçük kartlar halinde bir hat üstünde dizildiği düzen. İlk durak ana ekrandır; hat satır sonunda
 * kıvrılıp geri döner, böylece yan yana gelecek ekranlar burada da birbirine bağlı durur. Ölçüler piksel.
 */
data class OverviewGrid(
  val screen: Size,
  val count: Int,
  val columns: Int,
  /** Tam ekranların arasındaki boşluk. */
  val pageGap: Float,
  /** Kartların arası. */
  val gap: Float,
  /** Hattın kıvrıldığı kenar payı. */
  val edge: Float,
  /** Kartın altından hatta kadar. */
  val stop: Float,
  /** Kartın altında durak ve yazılar için ayrılan yer. */
  val label: Float,
  val top: Float,
  val bottom: Float,
) {
  val card: Size = run {
    val width = (screen.width - 2 * edge - gap * (columns - 1)) / columns
    Size(width, min(width * CARD_ASPECT, width / screen.width * screen.height))
  }

  /** Yan yana duran tam ekranlar arasındaki adım. */
  val pageStride = screen.width + pageGap

  private val rowStride = card.height + label + gap
  private val rows = (count + columns - 1) / columns

  val maxScroll = max(0f, top + rows * rowStride + bottom - screen.height)

  fun slot(index: Int): Offset =
    Offset(edge + columnOf(index) * (card.width + gap), top + index / columns * rowStride)

  /** Çift satırlar soldan sağa, tek satırlar sağdan sola gider. */
  private fun columnOf(index: Int) = (index % columns).let { if (index / columns % 2 == 0) it else columns - 1 - it }

  /** Kartın altındaki durağın yeri. */
  fun stopAt(index: Int): Offset = slot(index) + Offset(card.width / 2, card.height + stop)

  /** [index] sırasındaki kartı ekranın ortasına en çok yaklaştıran kaydırma. */
  fun scrollToShow(index: Int): Float =
    (slot(index).y + card.height / 2 - screen.height / 2).coerceIn(0f, maxScroll)

  fun isNearView(index: Int, scroll: Float): Boolean {
    val y = slot(index).y - scroll
    return y > -2 * rowStride && y < screen.height + rowStride
  }

  /**
   * Sürüklenen kartın gireceği sıra. Yeni yer eskisinden belirgin biçimde yakın değilse [current] kalır;
   * yoksa parmak iki yerin tam ortasında titrerken kartlar ileri geri zıplar.
   */
  fun slotFor(topLeft: Offset, current: Int): Int {
    fun distance(index: Int) = (slot(index) - topLeft).getDistance()
    // İlk durak hep ana ekranındır.
    val nearest = (1 until count).minBy(::distance)
    return if (distance(nearest) < distance(current) - card.width * 0.08f) nearest else current
  }
}

fun lerp(from: Float, to: Float, fraction: Float) = from + (to - from) * fraction

fun lerpRect(from: Rect, to: Rect, fraction: Float) =
  Rect(
    lerp(from.left, to.left, fraction),
    lerp(from.top, to.top, fraction),
    lerp(from.right, to.right, fraction),
    lerp(from.bottom, to.bottom, fraction),
  )

/** Parmak kalkınca panel açık mı kalsın? Hızlı bir hareket yönünü, yavaş bir hareket gidilen yolu belirler. */
fun opensOnRelease(progress: Float, velocityDp: Float, wasOpen: Boolean): Boolean =
  when {
    velocityDp > 400f -> true
    velocityDp < -400f -> false
    wasOpen -> progress > 0.7f
    else -> progress > 0.3f
  }

fun <T> List<T>.withMoved(from: Int, to: Int): List<T> = toMutableList().apply { add(to, removeAt(from)) }
