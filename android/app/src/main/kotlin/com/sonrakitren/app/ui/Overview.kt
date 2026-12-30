package com.sonrakitren.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.verticalScrollAxisRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Panelde gösterilecek bir ekran. */
class OverviewItem(
  /** Kartın altındaki durak adı ve yön. */
  val label: String,
  val detail: String?,
  val color: Color,
  /** Ekran okuyucunun söyleyeceği. */
  val spoken: String,
  val content: @Composable () -> Unit,
)

/**
 * macOS Mission Control gibi: bütün ekranlar canlı küçük kartlar olarak, ana ekrandan başlayan bir hatta dizilir.
 * Karta dokununca o ekran büyür; basılı tutup sürükleyince sırası değişir.
 *
 * Panel kapalıyken de kurulabilir: kartlar hazır bekler, yerleştirilmez, çizilmez ve okunmaz. Böylece çekme hareketi
 * sırasında yalnız hareket kalır; yavaş telefonlarda da takılmaz.
 */
@Composable
fun Overview(state: OverviewState, itemFor: (String) -> OverviewItem?, modifier: Modifier = Modifier) {
  BackHandler(enabled = state.isTouchable) { state.close() }

  // Kapalıyken kartlar aralıklı, açıkken kare başına bir tane kurulur; hiçbir kareye bütün yük binmez.
  var budget by remember { mutableIntStateOf(0) }
  LaunchedEffect(state) {
    snapshotFlow { state.items.size }.collectLatest { size ->
      while (budget < size) {
        if (state.isVisible) withFrameNanos {} else delay(60)
        budget += 1
      }
    }
  }
  val shown by remember(state) {
    derivedStateOf { state.nearbyItems().filterIndexed { index, id -> id == state.focusedId || index < budget || budget >= state.items.size } }
  }

  Box(
    modifier
      .fillMaxSize()
      .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { if (state.isVisible) placeable.place(0, 0) }
      }
      .background(SignColors.Navy)
      .then(
        if (!state.isVisible) Modifier.clearAndSetSemantics {}
        else
          Modifier.semantics {
            testTag = "overview"
            verticalScrollAxisRange = ScrollAxisRange({ state.scroll }, { state.grid?.maxScroll ?: 0f })
            scrollBy { _, y ->
              state.scrollBy(y)
              true
            }
          }
      )
  ) {
    if (state.order.size > 1) {
      Text(
        state.placeOfDragged(itemFor) ?: "Sıralamak için basılı tutup sürükle",
        Modifier.fillMaxWidth()
          .zIndex(2f)
          .windowInsetsPadding(WindowInsets.statusBars)
          .padding(top = 14.dp)
          .graphicsLayer {
            // Üst üste binen bir şey yok; saydamlaşırken geçici bir katmana çizilmesin.
            compositingStrategy = CompositingStrategy.ModulateAlpha
            alpha = late(state.progress)
            translationY = -state.scroll
          },
        style = SignText,
        color = SignColors.White,
        // Yazı ne kadar büyütülürse büyütülsün kartların üstündeki şeride sığar.
        autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = with(LocalDensity.current) { minOf(18.sp.toPx(), 21.dp.toPx()).toSp() }),
        maxLines = 1,
        textAlign = TextAlign.Center,
      )
    }
    Line(state) { id -> itemFor(id)?.color ?: SignColors.White }
    for (id in shown) {
      key(id) {
        val item = itemFor(id)
        if (item != null) {
          val z = if (id == state.topId) 1f else 0f
          Card(state, id, item, Modifier.zIndex(z))
          Label(state, id, item, Modifier.zIndex(z))
        }
      }
    }
    // Listenin altından geçtiği saat ve pil simgeleri okunur kalsın.
    Box(
      Modifier.fillMaxWidth()
        .windowInsetsTopHeight(WindowInsets.statusBars)
        .zIndex(2f)
        .graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = late(state.progress) * (state.scroll / 24.dp.toPx()).coerceAtMost(1f) }
        .background(SignColors.Navy.copy(alpha = 0.88f))
    )
    if (state.isTouchable) TouchLayer(state, Modifier.matchParentSize().zIndex(2f))
  }
}

/** Sürüklenen kartın nereye geleceği, sözle. */
private fun OverviewState.placeOfDragged(itemFor: (String) -> OverviewItem?): String? {
  val index = items.indexOf(draggedId ?: return null)
  if (index < 1) return null
  if (index == 1) return "Ana ekranın hemen yanına gelecek"
  val before = itemFor(items[index - 1]) ?: return null
  return "Şundan sonra gelecek: ${before.label}, ${before.detail}"
}

/** Kartları gezilme sırasıyla birbirine bağlayan hat ve durakları. Kart sürüklenirken gireceği durak büyür. */
@Composable
private fun Line(state: OverviewState, colorOf: (String) -> Color) {
  val target = state.items.indexOf(state.draggedId)
  val grow = animateFloatAsState(if (target > 0) 1f else 0f, spring(0.6f, 500f), label = "stop")
  Spacer(
    Modifier.fillMaxSize().drawWithCache {
      val grid = state.grid
      val path = grid?.let { linePath(it, bend = 15.dp.toPx(), radius = 22.dp.toPx()) }
      val line = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
      onDrawBehind {
        val alpha = late(state.progress)
        if (grid == null || path == null || alpha == 0f) return@onDrawBehind
        translate(top = -state.scroll) {
          drawPath(path, SignColors.White, alpha, line)
          state.items.take(grid.count).forEachIndexed { index, id ->
            val center = grid.stopAt(index)
            val radius = 9.dp.toPx() + if (index == target) 6.dp.toPx() * grow.value else 0f
            drawCircle(SignColors.White, radius, center, alpha)
            // Ana ekranın durağı, uygulamanın her yerindeki gibi bir halkadır.
            drawCircle(if (id == HOME) SignColors.Navy else colorOf(id), radius - if (id == HOME) 5.dp.toPx() else 3.dp.toPx(), center, alpha)
          }
        }
      }
    }
  )
}

/** Satır sonunda, alttaki kartın dışından dolaşıp geri dönen hat. */
private fun linePath(grid: OverviewGrid, bend: Float, radius: Float) =
  Path().apply {
    val start = grid.stopAt(0)
    moveTo(start.x, start.y)
    for (index in 1 until grid.count) {
      val from = grid.stopAt(index - 1)
      val to = grid.stopAt(index)
      if (from.y != to.y) {
        val right = index / grid.columns % 2 == 1
        val side = if (right) from.x + grid.card.width / 2 + bend else from.x - grid.card.width / 2 - bend
        val inner = if (right) side - radius else side + radius
        lineTo(inner, from.y)
        quadraticTo(side, from.y, side, from.y + radius)
        lineTo(side, to.y - radius)
        quadraticTo(side, to.y, inner, to.y)
      }
      lineTo(to.x, to.y)
    }
  }

/** Yazılar kartlar yerine yaklaşırken belirir. */
private fun late(progress: Float) = ((progress - 0.6f) / 0.4f).coerceIn(0f, 1f)

@Composable
private fun Card(state: OverviewState, id: String, item: OverviewItem, modifier: Modifier) {
  val lift = animateFloatAsState(if (state.draggedId == id) 1f else 0f, spring(0.7f, 500f), label = "lift")
  Box(
    modifier
      .layout { measurable, constraints ->
        // İçerik hep tam ekran ölçüsünde kurulur, yalnızca küçültülerek çizilir; hareket sırasında yeniden yerleşmez.
        val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, constraints.maxHeight))
        layout(placeable.width, placeable.height) {
          placeable.placeWithLayer(0, 0) {
            val rect = state.rectOf(id)
            val scale = rect.width / placeable.width
            val grown = 1f + 0.06f * lift.value
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = scale * grown
            scaleY = scale * grown
            translationX = rect.left - rect.width * (grown - 1f) / 2
            translationY = rect.top - rect.height * (grown - 1f) / 2
            shadowElevation = (24.dp.toPx() * lift.value).coerceAtLeast(0f)
            shape = CardShape(rect.height / scale, 16.dp.toPx() * state.progress / scale)
            clip = true
          }
        }
      }
      .clearAndSetSemantics {
        testTag = "card:$id"
        contentDescription = item.spoken
        role = Role.Button
        onClick("Aç") {
          state.close(id)
          true
        }
        if (id != HOME) {
          customActions =
            listOf(
              CustomAccessibilityAction("Öne taşı") { state.move(id, -1) },
              CustomAccessibilityAction("Geriye taşı") { state.move(id, 1) },
            )
        }
      }
  ) {
    item.content()
  }
}

/** Tam ekran içeriğin üstten [height] kadarını, köşeleri yuvarlatarak gösterir. */
private class CardShape(private val height: Float, private val radius: Float) : Shape {
  override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
    Outline.Rounded(RoundRect(Rect(0f, 0f, size.width, height.coerceAtMost(size.height)), CornerRadius(radius)))
}

@Composable
private fun Label(state: OverviewState, id: String, item: OverviewItem, modifier: Modifier) {
  val lift = animateFloatAsState(if (state.draggedId == id) 1f else 0f, spring(0.7f, 500f), label = "label lift")
  Column(
    modifier
      .layout { measurable, constraints ->
        val width = state.grid?.card?.width?.roundToInt() ?: constraints.maxWidth
        val placeable = measurable.measure(Constraints.fixedWidth(width))
        layout(constraints.maxWidth, constraints.maxHeight) {
          placeable.placeWithLayer(0, 0) {
            val rect = state.rectOf(id)
            // Taşınırken başka kartların üstüne binmesin; adı kartın kendisinde de yazıyor.
            compositingStrategy = CompositingStrategy.ModulateAlpha
            alpha = late(state.progress) * (1f - lift.value).coerceIn(0f, 1f)
            translationX = rect.center.x - width / 2f
            translationY = rect.bottom + (state.grid?.stop ?: 0f) + 14.dp.toPx()
          }
        }
      }
      .clearAndSetSemantics {},
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      item.label,
      style = SignText,
      color = item.color,
      autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 17.sp, stepSize = 0.5.sp),
      lineHeight = 1.2.em,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    item.detail?.let {
      Text(it, style = SignText, color = SignColors.White, autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 15.sp, stepSize = 0.5.sp), lineHeight = 1.2.em, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

/** Kartların üstünde duran saydam katman. Kartlar hareket ederken bile dokunuşların ölçüldüğü yer sabit kalır. */
@Composable
private fun TouchLayer(state: OverviewState, modifier: Modifier) {
  val haptics = LocalHapticFeedback.current
  state.onSlotChange = { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
  Box(
    modifier
      .testTag("overview touch")
      .draggable(
        rememberDraggableState { state.pan(it) },
        Orientation.Vertical,
        onDragStopped = { velocity -> state.release(velocity) },
      )
      .pointerInput(state) {
        var stoppedFling = false
        detectTapGestures(
          onPress = { stoppedFling = state.stopFling() },
          // Boş bir dinleyici olsa da gerekli: basılı tutup bırakmak ekranı açmamalı.
          onLongPress = {},
          onTap = { point -> if (!stoppedFling && state.draggedId == null) state.close(state.cardAt(point) ?: state.labelAt(point) ?: state.focusedId) },
        )
      }
      .pointerInput(state) {
        detectDragGesturesAfterLongPress(
          onDragStart = { point -> if (state.lift(point)) haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
          onDrag = { change, _ -> state.dragTo(change.position) },
          onDragEnd = state::drop,
          onDragCancel = state::cancelDrag,
        )
      }
  )
}
