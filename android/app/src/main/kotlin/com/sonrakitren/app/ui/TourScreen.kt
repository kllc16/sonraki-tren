package com.sonrakitren.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.sonrakitren.app.R
import com.sonrakitren.app.reminder.DEFAULT_LEAD
import com.sonrakitren.app.reminder.Reminder
import com.sonrakitren.app.schedule.ColorLimits
import com.sonrakitren.app.schedule.Phase
import com.sonrakitren.app.schedule.SampleRoutes
import com.sonrakitren.app.schedule.approachAt
import com.sonrakitren.app.schedule.boardAt
import com.sonrakitren.app.schedule.routeOf
import java.time.LocalDateTime
import kotlin.math.absoluteValue

/** Tanıtımın durakları. [hint] denemeden önce, [done] denedikten sonra telefonun altında yazar. */
private enum class TourStop(val title: String, val text: String, val hint: String, val done: String) {
  Photo(
    "Fotoğraf çek",
    "Duraktaki tren saatlerinin fotoğrafını çek. Saatleri uygulama okur.",
    "Dene: yuvarlak düğmeye dokun",
    "Oldu! Okunan saatlere bakıp kaydedersin.",
  ),
  Colors("Renge bak", "Büyük sayı, trene kaç dakika kaldığıdır. Renk, acelen var mı söyler.", "Dene: renklere dokun", "Oldu! Ekran kendiliğinden renk değiştirir."),
  Swipe("Yana kaydır", "Her yönün kendi ekranı var. Öbür yöne yana kaydırarak geçersin.", "Dene: küçük ekranı sola kaydır", "Oldu! Bu da öbür yön."),
  Bell("Zile dokun", "Treni kaçırmamak için ziline dokun. Kalkmadan önce telefonun haber verir.", "Dene: bir zile dokun", "Oldu! Vakti gelince böyle haber gelir."),
  Overview("Aşağı çek", "Ekranı aşağı çekersen bütün yönlerini bir arada görürsün.", "Dene: küçük ekranı aşağı çek", "Oldu! Birine dokunursan o açılır."),
}

/**
 * Uygulamanın nasıl kullanıldığını denettirerek anlatır. Küçük telefonun içindekiler resim değil, uygulamanın kendi
 * ekranlarıdır; kullanıcının verisine dokunmaz. Soldaki tren her adımda durağa biraz daha yaklaşır.
 */
@Composable
fun TourScreen(limits: ColorLimits, onDone: () -> Unit, modifier: Modifier = Modifier) {
  var step by rememberSaveable { mutableIntStateOf(0) }
  // Geri dönülen adım baştan denenebilsin diye saklanmaz.
  var tried by remember(step) { mutableStateOf(false) }
  val last = TourStop.entries.lastIndex
  fun next() = if (step < last) step += 1 else onDone()
  fun back() { if (step > 0) step -= 1 }
  val latestNext by rememberUpdatedState { if (step < last) step += 1 }
  val latestBack by rememberUpdatedState(::back)
  BackHandler { if (step > 0) back() else onDone() }

  val marks = remember { RailMarks() }
  val position = animateFloatAsState(step / last.toFloat(), spring(stiffness = Spring.StiffnessVeryLow), label = "tour")
  Box(
    modifier.fillMaxSize()
      .background(SignColors.White)
      .pointerInput(Unit) {
        var moved = 0f
        detectHorizontalDragGestures(
          onDragStart = { moved = 0f },
          onDragEnd = { if (moved.absoluteValue > 48.dp.toPx()) if (moved < 0) latestNext() else latestBack() },
        ) { _, by -> moved += by }
      }
      .then(marks.containerMark)
      .drawBehind {
        drawRail(marks.ring, UntravelledRail, SignColors.Navy, SignColors.White) { x ->
          if (!marks.start.isNaN()) drawTrain(x, marks.ring, marks.start, position.value, SignColors.Navy, SignColors.White)
        }
      }
  ) {
    Column(
      Modifier.fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(start = ContentStart, end = ContentEnd, top = 32.dp, bottom = 20.dp)
    ) {
      val stop = TourStop.entries[step]
      StationTitle("Nasıl kullanılır, ${step + 1}/${last + 1}", stop.title, SignColors.Navy, marks, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
      Text(stop.text, Modifier.padding(top = 10.dp), style = SignText, color = SignColors.Navy, fontSize = 19.sp, lineHeight = 26.sp)
      AnimatedContent(
        step,
        Modifier.weight(1f).fillMaxWidth().padding(vertical = 14.dp),
        transitionSpec = {
          val way = if (targetState > initialState) 1 else -1
          (slideInHorizontally(tween(350)) { way * it / 3 } + fadeIn(tween(300))).togetherWith(slideOutHorizontally(tween(350)) { -way * it / 3 } + fadeOut(tween(180)))
        },
        label = "demo",
      ) { shown ->
        val onTried = { if (shown == step) tried = true }
        when (TourStop.entries[shown]) {
          TourStop.Photo -> PhotoDemo(limits, onTried)
          TourStop.Colors -> ColorsDemo(limits, onTried)
          TourStop.Swipe -> PagerDemo(limits, Hint.Swipe, onSwiped = onTried)
          TourStop.Bell -> PagerDemo(limits, Hint.Bell, onBell = onTried)
          TourStop.Overview -> PagerDemo(limits, Hint.Pull, onOverview = onTried)
        }
      }
      Text(
        if (tried) stop.done else stop.hint,
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        style = SignText,
        color = if (tried) SignColors.Green else SignColors.Navy,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        minLines = 2,
        fontWeight = FontWeight.Bold,
      )
      Row(marks.startMark.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (step > 0) SmallButton("Geri", ::back, Modifier.heightIn(min = 60.dp))
        Button(::next, Modifier.weight(1f).heightIn(min = 60.dp), shape = RoundedCornerShape(18.dp)) {
          Text(if (step == last) "Başla" else "Devam", fontSize = 20.sp, maxLines = 1)
        }
      }
    }
    if (step < last) {
      TextButton(onDone, Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 18.dp, end = 8.dp)) { Text("Atla") }
    }
  }
}

private val UntravelledRail = Color(0xFFCDD3E0)

/** Küçük telefon. İçindeki ekran gerçek boyunda kurulur, yoğunluk düşürülerek küçültülür; dokunuşlar aynen çalışır. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Phone(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
  BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
    val width = min(maxWidth, maxHeight * 0.5f)
    // Bölünmüş ekranda telefona yer kalmazsa yazılar yeter.
    if (width < 90.dp) return@BoxWithConstraints
    val real = LocalDensity.current
    val shape = RoundedCornerShape(width * 0.12f)
    Box(Modifier.size(width, min(maxHeight, width * 2)).clip(shape).background(SignColors.Navy).border(4.dp, SignColors.Navy, shape).padding(4.dp).clip(RoundedCornerShape(width * 0.1f))) {
      CompositionLocalProvider(LocalDensity provides Density(real.density * (width / ScreenWidth), 1f)) {
        Box(Modifier.fillMaxSize().consumeWindowInsets(WindowInsets.safeDrawing)) { content() }
      }
    }
  }
}

private val ScreenWidth = 360.dp
private val Morning = LocalDateTime.of(2026, 12, 25, 12, 24, 10)
/** Yeşil Sincan ekranından kırmızı Kayaş ekranına kayılır. */
private val TourRoutes = SampleRoutes.reversed()

@Composable
private fun PhotoDemo(limits: ColorLimits, onTaken: () -> Unit) {
  var taken by remember { mutableStateOf(false) }
  val flash = remember { Animatable(0f) }
  LaunchedEffect(taken) {
    if (taken) {
      flash.snapTo(1f)
      flash.animateTo(0f, tween(700))
    }
  }
  Phone {
    AnimatedContent(taken, transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(300)) }, label = "photo") { ready ->
      if (ready) StillScreen(limits) else Viewfinder { taken = true; onTaken() }
    }
    TouchHint(Hint.Shutter, visible = !taken)
    Canvas(Modifier.fillMaxSize()) { drawRect(SignColors.White, alpha = flash.value) }
  }
}

@Composable
private fun StillScreen(limits: ColorLimits) {
  val route = TourRoutes.first()
  RouteScreen(
    route.station,
    route.direction,
    route.boardAt(Morning.dayOfWeek, Morning.toLocalTime().toSecondOfDay() / 60, limits),
    { route.approachAt(Morning.dayOfWeek, Morning.toLocalTime().toSecondOfDay()) },
    bell = { Bell.Off },
  )
}

/** Kamera açılmış, duraktaki tabela görünüyor. */
@Composable
private fun Viewfinder(onTake: () -> Unit) {
  Column(Modifier.fillMaxSize().background(Color(0xFF39415F)).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(
      Modifier.weight(1f).fillMaxWidth().clearAndSetSemantics { contentDescription = "Kamerada tren saatleri tabelası" }.drawBehind {
        val arm = 34.dp.toPx()
        for (x in listOf(0f, size.width)) for (y in listOf(0f, size.height)) {
          val inward = Offset(if (x == 0f) arm else -arm, if (y == 0f) arm else -arm)
          drawLine(SignColors.White, Offset(x, y), Offset(x + inward.x, y), 5.dp.toPx(), StrokeCap.Round)
          drawLine(SignColors.White, Offset(x, y), Offset(x, y + inward.y), 5.dp.toPx(), StrokeCap.Round)
        }
      },
      contentAlignment = Alignment.Center,
    ) {
      Column(Modifier.graphicsLayer { rotationZ = -3f }.fillMaxWidth(0.86f).clip(RoundedCornerShape(10.dp)).background(SignColors.White)) {
        Column(Modifier.fillMaxWidth().background(Color(0xFF3371A1)).padding(horizontal = 16.dp, vertical = 12.dp)) {
          Text("Havadurağı", style = SignText, color = SignColors.White, fontSize = 18.sp)
          Text("Sincan yönü", style = SignText, color = SignColors.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
          listOf("10:07 10:22 10:37", "10:52 11:07 11:22", "11:37 11:52 12:07", "12:22 12:37 12:52", "13:07 13:22 13:37", "13:52 14:07 14:22").forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
              row.split(" ").forEach { Text(it, style = SignText, color = SignColors.Navy, fontSize = 23.sp, fontWeight = FontWeight.Bold) }
            }
          }
        }
      }
    }
    Box(
      Modifier.padding(top = 24.dp).size(92.dp).clip(CircleShape).border(6.dp, SignColors.White, CircleShape).padding(12.dp).clip(CircleShape).background(SignColors.White)
        .selectable(false, onClick = onTake)
        .clearAndSetSemantics {
          contentDescription = "Fotoğraf çek"
          role = Role.Button
          onClick { onTake(); true }
        }
    )
  }
}

/** Bir treni üç ayrı anda gösterir; dakikalar kullanıcının kendi renk sınırlarına uyar. */
@Composable
private fun ColorsDemo(limits: ColorLimits, onTried: () -> Unit) {
  val train = 12 * 60 + 39
  val route = remember { routeOf("Havadurağı", "Sincan", listOf(10 * 60, train, train + 15, train + 30, train + 45)) }
  var phase by remember { mutableStateOf(Phase.Relaxed) }
  fun minutesIn(phase: Phase) =
    when (phase) {
      Phase.Relaxed -> limits.yellowFrom + 3
      Phase.Ready -> limits.redFrom + (limits.yellowFrom - limits.redFrom + 1) / 2
      Phase.Hurry -> (limits.redFrom - 1).coerceAtLeast(1)
    }
  Column {
    Phone(Modifier.weight(1f).clearAndSetSemantics { contentDescription = "${minutesIn(phase)} dakika kaldı" }) {
      val now = train - minutesIn(phase)
      RouteScreen("Havadurağı", "Sincan", route.boardAt(Morning.dayOfWeek, now, limits), { route.approachAt(Morning.dayOfWeek, now * 60) })
    }
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      for ((choice, label) in listOf(Phase.Relaxed to "Rahat ol", Phase.Ready to "Hazırlan", Phase.Hurry to "Acele et")) {
        val colors = choice.colors()
        val shape = RoundedCornerShape(16.dp)
        Column(
          Modifier.weight(1f)
            .heightIn(min = 60.dp)
            .then(if (choice == phase) Modifier.border(4.dp, SignColors.Navy, shape) else Modifier)
            .padding(6.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(colors.field)
            .selectable(choice == phase, role = Role.RadioButton) {
              phase = choice
              onTried()
            }
            .padding(horizontal = 4.dp, vertical = 7.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text("${minutesIn(choice)} dk", style = SignText, color = colors.ink, fontSize = 15.sp, maxLines = 1)
          Text(
            label,
            style = SignText,
            color = colors.ink,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 17.sp, stepSize = 1.sp),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
        }
      }
    }
  }
}

/** Uygulamanın kendi sayfaları, örnek saatlerle: kaydırma, zil ve aşağı çekme gerçekten çalışır. */
@Composable
private fun PagerDemo(limits: ColorLimits, hint: Hint, onSwiped: () -> Unit = {}, onBell: () -> Unit = {}, onOverview: () -> Unit = {}) {
  var routes by remember { mutableStateOf(TourRoutes) }
  var reminders by remember { mutableStateOf(emptySet<Reminder>()) }
  var used by remember { mutableStateOf(false) }
  Phone {
    RoutePager(
      routes = routes,
      now = { Morning },
      limits = limits,
      reminders = reminders,
      onToggleReminder = { reminder ->
        reminders = if (reminder in reminders) reminders - reminder else setOf(reminder)
        if (hint == Hint.Bell) used = true
        onBell()
      },
      initialRouteId = TourRoutes.first().id,
      onRouteSettled = { route ->
        if (route.id != TourRoutes.first().id) {
          if (hint == Hint.Swipe) used = true
          onSwiped()
        }
      },
      onReorder = { ids -> routes = routes.sortedBy { ids.indexOf(it.id) } },
      onOverviewOpened = {
        if (hint == Hint.Pull) used = true
        onOverview()
      },
    ) { _, _ -> TourHome() }
    TouchHint(hint, visible = !used)
    AnimatedVisibility(
      hint == Hint.Bell && reminders.isNotEmpty(),
      enter = slideInVertically(spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow)) { -it * 2 },
      exit = slideOutVertically { -it * 2 },
    ) {
      reminders.firstOrNull()?.let { Notification(it) }
    }
  }
}

@Composable
private fun TourHome() {
  val marks = remember { RailMarks() }
  Box(
    Modifier.fillMaxSize().background(SignColors.White).then(marks.containerMark)
      .drawBehind { drawRail(marks.ring, SignColors.Navy, SignColors.Navy, SignColors.White) }
      .padding(top = 32.dp, start = ContentStart, end = ContentEnd)
  ) {
    StationTitle("Sonraki Tren", "Tabela ekle", SignColors.Navy, marks)
  }
}

/** Gerçek bildirimin yazılarıyla. */
@Composable
private fun Notification(reminder: Reminder) {
  Row(
    Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(24.dp)).background(SignColors.White).border(3.dp, SignColors.Navy, RoundedCornerShape(24.dp)).padding(16.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(Modifier.size(44.dp).background(SignColors.Navy, CircleShape), contentAlignment = Alignment.Center) {
      Icon(painterResource(R.drawable.ic_bell_on), contentDescription = null, Modifier.size(26.dp), tint = SignColors.White)
    }
    Column {
      Text("Trene $DEFAULT_LEAD dk kaldı", style = SignText, color = SignColors.Navy, fontSize = 23.sp, fontWeight = FontWeight.Bold)
      Text("%02d:%02d, Sincan yönü".format(reminder.departure.hour, reminder.departure.minute), style = SignText, color = SignColors.Navy, fontSize = 19.sp)
    }
  }
}

private enum class Hint { Shutter, Swipe, Bell, Pull }

/** Ne yapılacağını gösteren parmak izi. Yalnızca çizimdir, dokunuşları altındaki ekrana bırakır. */
@Composable
private fun TouchHint(hint: Hint, visible: Boolean) {
  AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
    val time by rememberInfiniteTransition(label = "hint").animateFloat(0f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing)), label = "hint")
    Canvas(Modifier.fillMaxSize()) {
      // Basar, gider, kalkar; kalan sürede bekler.
      val travel = FastOutSlowInEasing.transform(((time - 0.2f) / 0.45f).coerceIn(0f, 1f))
      val alpha = minOf(time / 0.15f, (0.85f - time) / 0.15f).coerceIn(0f, 1f)
      val center =
        when (hint) {
          Hint.Shutter -> Offset(size.width / 2, size.height - 70.dp.toPx())
          // Zilli ilk satır: altta sayfa göstergesi, üç sonraki tren ve aradaki boşluk var.
          Hint.Bell -> Offset(size.width - 42.dp.toPx(), size.height - 264.dp.toPx())
          Hint.Swipe -> Offset(size.width * (0.8f - 0.55f * travel), size.height * 0.52f)
          Hint.Pull -> Offset(size.width * 0.6f, size.height * (0.16f + 0.4f * travel))
        }
      val pressed = if (hint == Hint.Shutter || hint == Hint.Bell) 1f - 0.25f * kotlin.math.sin(travel * Math.PI.toFloat()) else 1f
      drawCircle(SignColors.White, 34.dp.toPx() * pressed, center, alpha = alpha * 0.55f)
      drawCircle(SignColors.Navy, 34.dp.toPx() * pressed, center, alpha = alpha, style = Stroke(6.dp.toPx()))
    }
  }
}
