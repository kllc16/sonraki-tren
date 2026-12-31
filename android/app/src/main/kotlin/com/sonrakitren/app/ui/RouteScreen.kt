package com.sonrakitren.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.sonrakitren.app.R
import com.sonrakitren.app.schedule.Board
import com.sonrakitren.app.schedule.Days
import com.sonrakitren.app.schedule.Departure
import com.sonrakitren.app.schedule.Phase
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest

/** Bir trenin zili: haber verilemeyecek kadar yakınsa hiç görünmez. */
enum class Bell { None, Off, On }

/** Sayfa göstergesinin ve sistem çubuğunun üstünde boş bırakılan yer. */
internal val PageStopsHeight = 56.dp

/**
 * Tek yönün tam ekranı. Soldaki hat, durağa gelen treni gösterir: tren kendi satırından halkaya yükselir, sonraki
 * trenler hattın devamında bekler. [approach], trenin ne kadar yol aldığıdır (0-1); her saniye değiştiği için ekranı baştan
 * kurmadan, yalnız treni oynatarak izlenir.
 */
@Composable
fun RouteScreen(
  station: String,
  direction: String,
  board: Board,
  approach: () -> Float,
  modifier: Modifier = Modifier,
  bell: (Departure) -> Bell = { Bell.None },
  onBell: (Departure) -> Unit = {},
  stationColor: Color = StationPalette.first(),
  /** İnilecek durak; seçilmediyse null. */
  destination: String? = null,
  /** Kalkış saatinden varış saatine. */
  arrivals: Map<String, String> = emptyMap(),
  /** Durak seçtirir; varış saati bilinmeyen yönde null, düğme görünmez. */
  onDestination: (() -> Unit)? = null,
) {
  val table =
    when (board.table) {
      Days.All -> null
      Days.Weekday -> "Hafta içi saatleri"
      Days.Weekend -> "Hafta sonu saatleri"
    }
  val colors = board.colors()
  val field = animateColorAsState(colors.field, tween(900), label = "field")
  val rail = animateColorAsState(colors.rail, tween(900), label = "rail")
  val ink by animateColorAsState(colors.ink, tween(900), label = "ink")
  val position = trainPosition(approach)
  val running = board is Board.Countdown

  BoxWithConstraints(modifier.fillMaxSize().drawBehind { drawRect(field.value) }) {
    // Yatay ekranda sonraki trenler alta sığmaz, sayının sağında durur.
    val wide = maxWidth > maxHeight
    val room = maxHeight / LocalDensity.current.fontScale - 30.dp - (if (onDestination != null) DestinationHeight + 24.dp else 0.dp)
    val following =
      board.following.take(
        when {
          room < 300.dp -> 1
          wide -> 3
          room < 460.dp -> 0
          room < 540.dp -> 1
          room < 620.dp -> 2
          else -> 3
        }
      )
    val marks = remember(wide) { RailMarks() }
    Box(
      Modifier.fillMaxSize()
        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
        .then(marks.containerMark)
        .drawBehind {
          drawRail(marks.ring, rail.value, ink, field.value) { x ->
            val start = if (marks.start.isNaN()) size.height - 60.dp.toPx() else marks.start
            if (running) drawTrain(x, marks.ring, start, position.value, ink, field.value)
          }
        }
    ) {
      val frame =
        Modifier.fillMaxSize()
          .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.navigationBars))
          .padding(top = if (wide) 18.dp else 32.dp, bottom = PageStopsHeight, start = ContentStart, end = ContentEnd)
      val title = @Composable { RouteTitle(station, stationColor, "$direction yönü", table, ink, if (running) SignColors.Navy else ClosedPlate, marks) }
      val main = @Composable { modifier: Modifier ->
        when (board) {
          is Board.Countdown -> Countdown(board, ink, modifier)
          is Board.Closed -> Closed(board, ink, modifier)
        }
      }
      val trains = @Composable { onRail: Boolean ->
        val label =
          when {
            board is Board.Closed -> "${board.next.time} ilk tren"
            board is Board.Countdown && board.isLastOfDay -> "${board.next.time}, günün son treni"
            else -> "${board.next.time} treni"
          }
        val stop = if (onRail && !running) Modifier.railStop(ink) else Modifier
        if (onDestination != null) DestinationButton(destination, ink, onDestination)
        TrainRow(board.next, label, null, arrivals[board.next.time], bell(board.next), ink, field, { onBell(board.next) }, stop.then(if (onRail) marks.startMark else Modifier))
        Column(Modifier.padding(top = if (wide) 0.dp else 12.dp)) {
          following.forEach { train ->
            TrainRow(train, train.time, train.minutesUntil.asDuration(), arrivals[train.time], bell(train), ink, field, { onBell(train) }, if (onRail) Modifier.railStop(ink) else Modifier)
          }
        }
      }

      if (wide) {
        Row(frame, horizontalArrangement = Arrangement.spacedBy(32.dp)) {
          Column(Modifier.weight(1.15f).fillMaxHeight()) {
            title()
            main(Modifier.weight(1f).fillMaxWidth())
          }
          Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) { trains(false) }
        }
      } else {
        Column(frame) {
          title()
          main(Modifier.weight(1f).fillMaxWidth())
          trains(true)
        }
      }
    }
  }
}

/** Kapalı ekran da lacivert olduğundan tabelası biraz daha açıktır. */
private val ClosedPlate = Color(0xFF33407A)

/** Üstte trenin gittiği yön, altında durak tabelası. Tren tabelanın yanındaki halkaya gelir. */
@Composable
private fun RouteTitle(station: String, stationColor: Color, direction: String, table: String?, ink: Color, plate: Color, marks: RailMarks) {
  if (table != null) Text(table, style = SignText, color = ink, fontSize = 20.sp, lineHeight = 24.sp, maxLines = 1)
  DirectionText(direction, ink)
  StationPlate(station, stationColor, Modifier.padding(top = 10.dp).then(marks.ringMark), plate)
}

/** Trenin hattaki yeri. Tren kalkınca geri gitmez: duraktan çıkar, arkadaki kendi satırından yola koyulur. */
@Composable
private fun trainPosition(approach: () -> Float): State<Float> {
  val latest by rememberUpdatedState(approach)
  val position = remember { Animatable(Snapshot.withoutReadObservation { approach() }) }
  LaunchedEffect(position) {
    snapshotFlow { latest() }.collectLatest { target ->
      if (target < position.value - 0.5f) {
        position.animateTo(1.25f, tween(600, easing = FastOutLinearInEasing))
        position.snapTo(-0.25f)
      }
      position.animateTo(target, spring(stiffness = Spring.StiffnessVeryLow))
    }
  }
  return position.asState()
}

@Composable
private fun Countdown(board: Board.Countdown, ink: Color, modifier: Modifier) {
  val minutes = board.next.minutesUntil
  val hurry = board.phase == Phase.Hurry
  val spoken = if (minutes == 0) "Şimdi kalkıyor, ${board.next.time} treni" else "$minutes dakika kaldı, ${board.next.time} treni"

  BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription = spoken }, contentAlignment = Alignment.CenterStart) {
    val fit = rememberNumberFit()
    if (minutes == 0) {
      val size = min(fit(maxWidth, "Şimdi"), maxHeight * 0.55f)
      Column {
        Text("Şimdi", style = BigNumber, color = ink, fontSize = size.asSp(), lineHeight = (size * 1.05f).asSp(), maxLines = 1, softWrap = false)
        Text("kalkıyor", style = SignText, color = ink, fontSize = min(size * 0.45f, 40.dp).asSp(), fontWeight = FontWeight.Bold)
      }
    } else {
      // Birim, dar yerde sayının yanında ezilmesin diye onunla birlikte küçülür.
      val unitSize = min(maxHeight * 0.3f, 46.dp)
      val sonSize = min(maxHeight * 0.16f, 34.dp)
      val unit = if (hurry) "dk!" else "dk"
      val width = maxWidth - fit.width("dk!", unitSize) - UnitGap
      // Bütün iki haneli sayılar aynı boyda: dakika değişirken yazı büyüyüp küçülmez.
      val height = maxHeight - (if (hurry) sonSize * 1.5f else 0.dp) - 16.dp
      val size = min(fit(width, "8".repeat(minutes.toString().length)), min(height / DIGIT_HEIGHT, 330.dp))
      Column {
        if (hurry) Text("Son", style = SignText, color = ink, fontSize = sonSize.asSp(), lineHeight = (sonSize * 1.5f).asSp(), fontWeight = FontWeight.Bold)
        Row {
          RollingNumber(minutes, ink, size.asSp(), Modifier.alignByBaseline())
          Text(
            unit,
            Modifier.alignByBaseline().padding(start = UnitGap),
            style = SignText,
            color = ink,
            fontSize = unitSize.asSp(),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
          )
        }
      }
    }
  }
}

private val UnitGap = 12.dp

/** Bricolage rakamlarının yazı boyuna göre yüksekliği, üstte ve altta küçük payla. */
private const val DIGIT_HEIGHT = 0.7f
private const val CAP_HEIGHT = 0.66f

/** Dev yazının verilen genişliğe sığan en büyük boyu. */
private class NumberFit(private val widthPerSize: (String) -> Float, private val unitWidthPerSize: (String) -> Float) {
  operator fun invoke(width: Dp, text: String): Dp = width.coerceAtLeast(0.dp) / widthPerSize(text)

  fun width(unit: String, size: Dp): Dp = size * unitWidthPerSize(unit)
}

@Composable
private fun rememberNumberFit(): NumberFit {
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  return remember(measurer, density) {
    val size = with(density) { 100.dp.toSp() }
    fun perSize(text: String, style: TextStyle) =
      measurer.measure(text, style.copy(fontSize = size), softWrap = false).size.width / with(density) { 100.dp.toPx() }
    NumberFit({ perSize(it, BigNumber) }, { perSize(it, SignText.copy(fontWeight = FontWeight.Bold)) })
  }
}

/** Yazı tipinin harf kuyrukları için ayırdığı boşluğu atar; dev sayının kutusu yalnızca rakamlar kadardır. */
private fun Modifier.onlyDigits(size: TextUnit) = layout { measurable, constraints ->
  val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
  val height = (size.toPx() * DIGIT_HEIGHT).roundToInt()
  val baseline = (size.toPx() * (DIGIT_HEIGHT + CAP_HEIGHT) / 2).roundToInt()
  layout(placeable.width, height, mapOf(FirstBaseline to baseline)) { placeable.place(0, baseline - placeable[FirstBaseline]) }
}

/** Dakika düştükçe eski sayı aşağı iner, yenisi yukarıdan gelir. */
@Composable
private fun RollingNumber(value: Int, ink: Color, size: TextUnit, modifier: Modifier = Modifier) {
  AnimatedContent(
    targetState = value,
    modifier = modifier,
    transitionSpec = {
      val motion = spring<IntOffset>(Spring.DampingRatioLowBouncy, Spring.StiffnessLow)
      (slideInVertically(motion) { -it / 3 } + fadeIn(tween(250)))
        .togetherWith(slideOutVertically(tween(250)) { it / 3 } + fadeOut(tween(180)))
        .using(SizeTransform(clip = false))
    },
    label = "minutes",
  ) { minutes ->
    Text(minutes.toString(), Modifier.onlyDigits(size), style = BigNumber, color = ink, fontSize = size, maxLines = 1, softWrap = false)
  }
}

@Composable
private fun Closed(board: Board.Closed, ink: Color, modifier: Modifier) {
  BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
    val fit = rememberNumberFit()
    val size = min(fit(maxWidth, "00:00") * 0.96f, maxHeight * 0.6f)
    Column {
      Text("Seferler bitti", style = SignText, color = ink, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1)
      Text(board.next.time, style = BigNumber.copy(letterSpacing = 0.005.em), color = ink, fontSize = size.asSp(), lineHeight = size.asSp(), maxLines = 1, softWrap = false)
    }
  }
}

private val DestinationHeight = 48.dp

/** İnilecek durağı gösterir ve değiştirir. */
@Composable
private fun DestinationButton(destination: String?, ink: Color, onClick: () -> Unit) {
  Box(
    Modifier.heightIn(min = DestinationHeight)
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClickLabel = "İneceğin durağı değiştir", role = Role.Button, onClick = onClick)
      .border(2.dp, ink, RoundedCornerShape(14.dp))
      .padding(horizontal = 14.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    Text(
      if (destination == null) "Nerede ineceksin?" else "İniş: $destination",
      style = SignText,
      color = ink,
      fontSize = 19.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/** Bir trenin satırı. Zili varsa satırın her yerine dokununca o tren için haber kurulur ya da kaldırılır. */
@Composable
private fun TrainRow(
  train: Departure,
  label: String,
  /** Sonraki trenlerde kalan süre; ilk trende büyük sayı zaten söylüyor. */
  wait: String?,
  /** İnilecek durağa varış saati; biliniyorsa sonraki trenlerde kalan sürenin yerine yazılır. */
  arrival: String?,
  bell: Bell,
  ink: Color,
  field: State<Color>,
  onBell: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val first = wait == null
  val spokenTrain = (if (wait == null) label else "Sonra ${train.time}, $wait") + (if (arrival == null) "" else ", varış $arrival")
  val touch =
    if (bell == Bell.None) Modifier.clearAndSetSemantics { contentDescription = spokenTrain }
    else
      Modifier.clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onBell)
        .clearAndSetSemantics {
          contentDescription = "$spokenTrain. ${train.time} treni kalkmadan haber ver"
          role = Role.Switch
          toggleableState = ToggleableState(bell == Bell.On)
          onClick { onBell(); true }
        }
  Row(
    modifier.then(touch).fillMaxWidth().heightIn(min = 56.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(if (first) Modifier.weight(1f) else Modifier) {
      Text(
        label,
        style = SignText,
        color = ink,
        fontSize = if (first) 31.sp else 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        maxLines = if (first) 2 else 1,
      )
      if (first && arrival != null) Text("varış $arrival", style = SignText, color = ink, fontSize = 21.sp, lineHeight = 25.sp, maxLines = 1)
    }
    if (wait != null) {
      Text(if (arrival == null) wait else "varış $arrival", Modifier.weight(1f), style = SignText, color = ink, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (bell != Bell.None) BellIcon(bell == Bell.On, ink, field)
  }
}

/** Kurulu zil dolu bir daire içindedir; kurulduğu anda kısa bir kez sallanır. */
@Composable
private fun BellIcon(on: Boolean, ink: Color, field: State<Color>) {
  val swing = remember { Animatable(0f) }
  var wasOn by remember { mutableStateOf(on) }
  LaunchedEffect(on) {
    if (on && !wasOn) {
      swing.animateTo(
        0f,
        keyframes {
          durationMillis = 600
          18f at 90
          -14f at 220
          9f at 350
          -4f at 470
        },
      )
    }
    wasOn = on
  }
  Box(Modifier.size(44.dp).then(if (on) Modifier.background(ink, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
    Icon(
      painterResource(if (on) R.drawable.ic_bell_on else R.drawable.ic_bell),
      contentDescription = null,
      Modifier.size(28.dp).graphicsLayer {
        transformOrigin = TransformOrigin(0.5f, 0.1f)
        rotationZ = swing.value
      },
      tint = if (on) field.value else ink,
    )
  }
}

internal fun Int.asDuration(): String = if (this < 60) "$this dk" else "${this / 60} sa ${this % 60} dk"

@Composable
private fun Dp.asSp(): TextUnit = with(LocalDensity.current) { toSp() }
