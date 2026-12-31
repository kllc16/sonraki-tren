package com.sonrakitren.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.sonrakitren.app.reminder.DEFAULT_LEAD
import com.sonrakitren.app.reminder.Reminder
import com.sonrakitren.app.schedule.ColorLimits
import com.sonrakitren.app.schedule.Departure
import com.sonrakitren.app.schedule.Route
import com.sonrakitren.app.schedule.Timetable
import com.sonrakitren.app.schedule.approachAt
import com.sonrakitren.app.schedule.arrivalsOf
import com.sonrakitren.app.schedule.boardAt
import com.sonrakitren.app.schedule.destinationsOf
import com.sonrakitren.app.schedule.forWalk
import com.sonrakitren.app.schedule.stationKey
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Ana ekran ve her yön bir tam ekran. Aradaki boşluk, macOS masaüstleri gibi ekranların ayrı olduğunu hissettirir.
 * Yana kaydırınca ekran değişir, aşağı çekince bütün ekranlar [Overview] panelinde dizilir.
 */
@Composable
fun RoutePager(
  routes: List<Route>,
  now: () -> LocalDateTime,
  modifier: Modifier = Modifier,
  limits: ColorLimits = ColorLimits(),
  walks: Map<String, Int> = emptyMap(),
  /** Durakların [StationPalette] içindeki sıraları. */
  stationColors: Map<String, Int> = emptyMap(),
  reminders: Set<Reminder> = emptySet(),
  reminderLead: Int = DEFAULT_LEAD,
  onToggleReminder: (Reminder) -> Unit = {},
  timetable: Timetable = Timetable(),
  /** Yönlerde inilecek duraklar, [Route.id] ile. */
  destinations: Map<String, String> = emptyMap(),
  onPickDestination: (Route) -> Unit = {},
  initialRouteId: String? = null,
  openRouteId: String? = null,
  onRouteOpened: () -> Unit = {},
  onRouteSettled: (Route) -> Unit = {},
  onReorder: (List<String>) -> Unit = {},
  /** Görünen ekranın zemini açık mı; saat ve pil simgeleri buna göre koyu ya da beyaz olur. */
  onLightPage: (Boolean) -> Unit = {},
  /** Toplu görünüm tam açıldı. */
  onOverviewOpened: () -> Unit = {},
  home: @Composable (scroll: ScrollState, openRoute: (Route) -> Unit) -> Unit,
) {
  val pager =
    rememberPagerState(initialPage = if (routes.isEmpty()) 0 else 1 + routes.indexOfFirst { it.id == initialRouteId }.coerceAtLeast(0)) {
      routes.size + 1
    }
  val homeScroll = rememberScrollState()
  val platformStretch = rememberOverscrollEffect()
  val stretch = remember(platformStretch) { platformStretch?.let(::SidewaysStretch) }
  val scope = rememberCoroutineScope()
  val latestRoutes by rememberUpdatedState(routes)
  val latestOnRouteSettled by rememberUpdatedState(onRouteSettled)
  val latestOnRouteOpened by rememberUpdatedState(onRouteOpened)
  val latestOnReorder by rememberUpdatedState(onReorder)
  val latestOnLightPage by rememberUpdatedState(onLightPage)
  val latestOnOverviewOpened by rememberUpdatedState(onOverviewOpened)

  fun limitsFor(route: Route) = limits.forWalk(walks[route.stationKey])
  fun colorOf(route: Route) = stationColor(route, stationColors)

  val latestNow by rememberUpdatedState(now)
  val minute by remember { derivedStateOf { latestNow().truncatedTo(ChronoUnit.MINUTES) } }

  // Tutamak ve sayfa göstergesi her ekranda yazının rengini alır.
  val inks by
    remember(routes, limits, walks) {
      derivedStateOf {
        listOf(SignColors.Navy) + routes.map { it.boardAt(minute.dayOfWeek, minute.hour * 60 + minute.minute, limitsFor(it)).colors().ink }
      }
    }
  val inkNow = {
    val position = pager.currentPage + pager.currentPageOffsetFraction
    val page = position.toInt().coerceIn(inks.indices)
    lerp(inks[page], inks[(page + 1).coerceAtMost(inks.lastIndex)], (position - page).coerceIn(0f, 1f))
  }

  fun pageOf(id: String?) = if (id == HOME) 0 else latestRoutes.indexOfFirst { it.id == id } + 1

  val density = LocalDensity.current
  val decay = rememberSplineBasedDecay<Float>()
  val overview =
    remember(density, decay) {
      OverviewState(
        scope,
        density.density,
        decay,
        showPage = { id -> pager.scrollToPage(pageOf(id)) },
        onReorder = { latestOnReorder(it) },
      )
    }
  fun showOverview() =
    overview.show(latestRoutes.getOrNull(pager.currentPage - 1)?.id ?: HOME, pager.currentPage + pager.currentPageOffsetFraction)

  LaunchedEffect(overview, routes) { overview.updateRoutes(routes.map { it.id }) }
  LaunchedEffect(pager) {
    snapshotFlow { latestRoutes.getOrNull(pager.settledPage - 1) }.filterNotNull().collect { latestOnRouteSettled(it) }
  }
  LaunchedEffect(overview, pager) {
    snapshotFlow { overview.progress < 0.5f && inks.getOrNull(pager.currentPage) == SignColors.Navy }.collect { latestOnLightPage(it) }
  }
  LaunchedEffect(overview) {
    snapshotFlow { overview.isVisible && overview.progress == 1f }.collect { if (it) latestOnOverviewOpened() }
  }
  LaunchedEffect(openRouteId) {
    if (openRouteId == null) return@LaunchedEffect
    val page = pageOf(openRouteId)
    if (page > 0) {
      if (overview.isVisible) overview.close(openRouteId) else pager.animateScrollToPage(page)
      latestOnRouteOpened()
    }
  }
  // Panel kapanırken yana kaydırmaya başlayan, altındaki ekranı hemen görmeli.
  LaunchedEffect(overview, pager) {
    snapshotFlow { pager.isScrollInProgress && overview.isVisible && !overview.isTouchable }.collect { if (it) overview.finishClosing() }
  }

  // Panel, ilk ekran oturduktan sonra ve parmak ekranda bir şey kaydırmazken arkada hazırlanır.
  var prepared by remember { mutableStateOf(false) }
  LaunchedEffect(pager) {
    delay(1_000)
    snapshotFlow { pager.isScrollInProgress || homeScroll.isScrollInProgress }.first { !it }
    prepared = true
  }

  val statusBar = WindowInsets.statusBars.getTop(density)
  val navigationBar = WindowInsets.navigationBars.getBottom(density)
  Box(
    modifier.fillMaxSize().background(SignColors.Navy).onSizeChanged { size ->
      overview.updateGrid(overviewGrid(size, routes.size, density, statusBar, navigationBar))
    }
  ) {
    SideEffect {
      // Boyut aynı kalsa da yön sayısı ya da çubukların yüksekliği değişmiş olabilir.
      overview.grid?.let { overview.updateGrid(overviewGrid(it.screen.toIntSize(), routes.size, density, statusBar, navigationBar)) }
    }
    Box(
      Modifier.fillMaxSize()
        .testTag("pages")
        .then(if (overview.isVisible) Modifier.clearAndSetSemantics {} else Modifier)
        // Panel açıkken görünmeyen sayfalar boşuna çizilmez.
        .drawWithContent { if (!overview.isVisible) drawContent() }
        // İşlev başvurusu değil lambda: başvurular eşit sayılır, yoğunluk değişince eski panel çekilir.
        .pullToOverview(overview) { showOverview() }
    ) {
      HorizontalPager(
        state = pager,
        pageSpacing = PageGap,
        overscrollEffect = stretch,
        beyondViewportPageCount = 1,
        key = { page -> if (page == 0) HOME else routes[page - 1].id },
        flingBehavior =
          PagerDefaults.flingBehavior(
            state = pager,
            snapAnimationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow),
          ),
      ) { page ->
        if (page == 0) {
          home(homeScroll) { route -> scope.launch { pager.animateScrollToPage(pageOf(route.id)) } }
        } else {
          RoutePage(routes[page - 1], now, limitsFor(routes[page - 1]), colorOf(routes[page - 1]), reminders, reminderLead, timetable, destinations[routes[page - 1].id], onPickDestination, onToggleReminder)
        }
      }
    }
    if (overview.isVisible || prepared) {
      Overview(
        overview,
        itemFor = { id ->
          if (id == HOME) {
            OverviewItem("Ana ekran", null, SignColors.White, "Ana ekran, tabela ekle ve ayarlar") {
              val scroll = rememberScrollState(remember { Snapshot.withoutReadObservation { homeScroll.value } })
              // Hazır bekleyen kart, ana ekranın kaldığı yeri izler.
              LaunchedEffect(scroll) {
                snapshotFlow { homeScroll.value.takeUnless { homeScroll.isScrollInProgress || overview.isVisible } }.filterNotNull().collect { scroll.scrollTo(it) }
              }
              home(scroll) {}
            }
          } else {
            routes.find { it.id == id }?.let { route ->
              OverviewItem(route.station, "${route.direction} yönü", colorOf(route), "${route.direction} yönü, ${route.station}") {
                RoutePage(route, now, limitsFor(route), colorOf(route), reminders, reminderLead, timetable, destinations[route.id])
              }
            }
          }
        },
      )
    }
    if (routes.isNotEmpty()) {
      val fade = Modifier.graphicsLayer {
        compositingStrategy = CompositingStrategy.ModulateAlpha
        alpha = (1f - overview.progress * 5).coerceIn(0f, 1f)
      }
      PullHandle(
        inkNow,
        Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).padding(top = 8.dp).then(fade).graphicsLayer {
          // Kaydırılmış ana ekran aşağı çekilince panel açılmaz; tutamak yazıların üstünde durup yanıltmasın.
          val home = 1f - (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
          alpha = 1f - home * (homeScroll.value / 24.dp.toPx()).coerceIn(0f, 1f)
        }
      )
      PageStops(
        pager,
        inkNow,
        Modifier.align(Alignment.BottomCenter)
          .windowInsetsPadding(WindowInsets.navigationBars)
          .then(
            if (overview.isVisible) Modifier.clearAndSetSemantics {}
            else
              Modifier.clickable(interactionSource = null, indication = null, onClickLabel = "Bütün ekranları göster", role = Role.Button) {
                if (showOverview()) overview.open()
              }.semantics { contentDescription = "Ekranlar" }
          )
          .padding(horizontal = 12.dp)
          .padding(top = 14.dp, bottom = 18.dp)
          .then(fade),
      )
    }
  }
}

@Composable
private fun RoutePage(
  route: Route,
  now: () -> LocalDateTime,
  limits: ColorLimits,
  stationColor: Color,
  reminders: Set<Reminder>,
  reminderLead: Int,
  timetable: Timetable,
  destination: String?,
  onPickDestination: (Route) -> Unit = {},
  onToggleReminder: (Reminder) -> Unit = {},
) {
  // Saat her saniye yenilenir ama yazılar yalnız dakika değişince; ekran arada baştan kurulmaz.
  val latestNow by rememberUpdatedState(now)
  val minute by remember { derivedStateOf { latestNow().truncatedTo(ChronoUnit.MINUTES) } }
  val board = remember(route, limits, minute) { route.boardAt(minute.dayOfWeek, minute.hour * 60 + minute.minute, limits) }
  val reachable = remember(route, timetable) { timetable.destinationsOf(route) }
  // Yeni tarifede kalmayan durak seçili sayılmaz.
  val stop = destination?.takeIf { it in reachable }
  val arrivals = remember(route, timetable, stop, board.table) { if (stop == null) emptyMap() else timetable.arrivalsOf(route, stop, board.table) }
  fun reminderFor(train: Departure) = Reminder(route.id, minute.plusMinutes(train.minutesUntil.toLong()))
  RouteScreen(
    station = route.station,
    direction = route.direction,
    board = board,
    approach = { latestNow().let { route.approachAt(it.dayOfWeek, it.toLocalTime().toSecondOfDay()) } },
    bell = { train ->
      when {
        // Haber verme vakti geçmiş.
        train.minutesUntil <= reminderLead -> Bell.None
        reminderFor(train) in reminders -> Bell.On
        else -> Bell.Off
      }
    },
    onBell = { train -> onToggleReminder(reminderFor(train)) },
    stationColor = stationColor,
    destination = stop,
    arrivals = arrivals,
    onDestination = if (reachable.isEmpty()) null else ({ onPickDestination(route) }),
  )
}

private val PageGap = 20.dp

private fun Size.toIntSize() = IntSize(width.roundToInt(), height.roundToInt())

private fun overviewGrid(size: IntSize, routeCount: Int, density: Density, statusBar: Int, navigationBar: Int) =
  with(density) {
    OverviewGrid(
      screen = size.toSize(),
      count = routeCount + 1,
      columns = (size.width / 130.dp.toPx()).toInt().coerceIn(3, 6),
      pageGap = PageGap.toPx(),
      gap = 14.dp.toPx(),
      edge = 30.dp.toPx(),
      stop = 20.dp.toPx(),
      label = 88.dp.toPx(),
      top = statusBar + 52.dp.toPx(),
      bottom = navigationBar.toFloat(),
    )
  }

/** Aşağı çekme hareketini panele bağlar. Yatay kaydırma ve ana ekranın kendi kaydırması etkilenmez. */
@Composable
private fun Modifier.pullToOverview(overview: OverviewState, show: () -> Boolean): Modifier {
  val latestShow by rememberUpdatedState(show)
  val scope = rememberCoroutineScope()
  val pull = { dy: Float -> if (overview.isVisible || (dy > 0 && latestShow())) overview.pull(dy) }
  val homePull = remember(overview) { HomePull(overview, pull) }
  return this
    .pointerInput(overview) {
      awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        homePull.contentScrolled = false
        do {
          val event = awaitPointerEvent(PointerEventPass.Final)
        } while (event.changes.any { it.pressed })
        // Sistem dokunuşu yarıda keserse bırakma haberi gelmeyebilir; panel yarı açık kalmasın.
        scope.launch {
          delay(100)
          if (overview.isPanning) overview.release(0f)
        }
      }
    }
    .nestedScroll(homePull)
    .draggable(rememberDraggableState(pull), Orientation.Vertical, onDragStopped = { velocity -> overview.release(velocity) })
}

/**
 * İlk ve son sayfadaki yana esneme. Ana ekranın dikey kayması da sayfalara haber verilir; Compose yatay payı sıfır olan
 * bu haberi "kenar tutuldu" sayar ve kimse bırakmadığı için sayfa esnemiş kalır, ekran durmadan yeniden çizilir.
 */
private class SidewaysStretch(private val platform: OverscrollEffect) : OverscrollEffect by platform {
  override fun applyToScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset =
    if (delta.x == 0f) performScroll(delta) else platform.applyToScroll(delta, source, performScroll)
}

/** Ana ekran en üstteyken aşağı çekilirse paneli açar. İçerik aynı harekette kaydıysa açmaz; yoksa yukarı dönen herkes paneli görür. */
private class HomePull(private val overview: OverviewState, private val pull: (Float) -> Unit) : NestedScrollConnection {
  var contentScrolled = false

  override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
    if (!overview.isPanning || source != NestedScrollSource.UserInput) return Offset.Zero
    pull(available.y)
    return Offset(0f, available.y)
  }

  override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
    if (source != NestedScrollSource.UserInput) return Offset.Zero
    if (consumed.y != 0f) contentScrolled = true
    if (contentScrolled || available.y <= 0) return Offset.Zero
    pull(available.y)
    return Offset(0f, available.y)
  }

  override suspend fun onPreFling(available: Velocity): Velocity {
    if (!overview.isPanning) return Velocity.Zero
    overview.release(available.y)
    return available
  }
}

/** Ekranın üstündeki tutamak: aşağı çekilebildiğini gösterir. */
@Composable
private fun PullHandle(ink: () -> Color, modifier: Modifier = Modifier) {
  Box(modifier.size(36.dp, 4.dp).drawBehind { drawRoundRect(ink(), cornerRadius = CornerRadius(size.height / 2), alpha = 0.5f) })
}

/** Sayfa göstergesi: bulunduğun ekran uzun, diğerleri nokta; en soldaki artı ana ekrandır. */
@Composable
private fun PageStops(pager: PagerState, ink: () -> Color, modifier: Modifier = Modifier) {
  // Çok yön varsa göstergeler sıklaşır, soldaki hatta değmez.
  val step = (220.dp / pager.pageCount).coerceAtMost(22.dp)
  Canvas(modifier.width(step * pager.pageCount + 24.dp).height(20.dp)) {
    val color = ink()
    val position = pager.currentPage + pager.currentPageOffsetFraction
    repeat(pager.pageCount) { page ->
      val nearness = (1f - (position - page).absoluteValue).coerceIn(0f, 1f)
      val center = Offset(12.dp.toPx() + step.toPx() * (page + 0.5f), size.height / 2)
      val alpha = 0.5f + 0.5f * nearness
      if (page == 0) {
        // Ana ekran bir yön değildir: artı işareti, yeni tabela eklenen yer.
        val arm = (5 + 2 * nearness).dp.toPx()
        val thickness = (2.5f + nearness).dp.toPx()
        val plus =
          Path().apply {
            addRoundRect(RoundRect(Rect(center - Offset(arm, thickness / 2), Size(2 * arm, thickness)), CornerRadius(thickness / 2)))
            addRoundRect(RoundRect(Rect(center - Offset(thickness / 2, arm), Size(thickness, 2 * arm)), CornerRadius(thickness / 2)))
          }
        drawPath(plus, color, alpha)
      } else {
        val dot = Size((8 + (step.value - 6).coerceIn(4f, 12f) * nearness).dp.toPx(), 8.dp.toPx())
        drawRoundRect(color, center - Offset(dot.width / 2, dot.height / 2), dot, CornerRadius(dot.height / 2), alpha = alpha)
      }
    }
  }
}
