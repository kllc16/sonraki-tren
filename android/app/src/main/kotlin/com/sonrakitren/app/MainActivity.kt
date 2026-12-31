package com.sonrakitren.app

import android.Manifest
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonrakitren.app.reminder.Reminder
import com.sonrakitren.app.scan.ScanProblem
import com.sonrakitren.app.schedule.Route
import com.sonrakitren.app.schedule.boardAt
import com.sonrakitren.app.schedule.destinationsOf
import com.sonrakitren.app.schedule.forWalk
import com.sonrakitren.app.schedule.isAt
import com.sonrakitren.app.schedule.stationKey
import com.sonrakitren.app.ui.EditScreen
import com.sonrakitren.app.ui.GeminiKeyDialog
import com.sonrakitren.app.ui.HomeScreen
import com.sonrakitren.app.ui.ReviewScreen
import com.sonrakitren.app.ui.RoutePager
import com.sonrakitren.app.ui.SignTheme
import com.sonrakitren.app.ui.StationDialog
import com.sonrakitren.app.ui.StationScreen
import com.sonrakitren.app.ui.TourScreen
import com.sonrakitren.app.ui.TripScreen
import com.sonrakitren.app.ui.rememberNow
import com.sonrakitren.app.widget.TrainWidget
import java.time.DayOfWeek
import java.time.temporal.ChronoUnit

private const val LAST_ROUTE = "last_route"
private const val TOUR_SEEN = "tour_seen"

class MainActivity : ComponentActivity() {
  private val model: AppViewModel by viewModels()

  private val pickPhoto = registerForActivityResult(PickVisualMedia()) { photo -> photo?.let(model::scan) }

  private val pickPdfs = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files -> model.importPdfs(files) }

  private fun openPdfPicker() = pickPdfs.launch(arrayOf("application/pdf"))

  private val takePhoto =
    registerForActivityResult(ActivityResultContracts.TakePicture()) { taken -> if (taken) model.scan(cameraPhoto()) }

  private var reminderAwaitingPermission: Reminder? = null

  private val askNotifications =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      val reminder = reminderAwaitingPermission
      reminderAwaitingPermission = null
      if (granted && reminder != null) addReminder(reminder) else if (!granted) say("Haber verebilmek için telefon ayarlarından bildirimlere izin ver.")
    }

  private fun toggleReminder(reminder: Reminder) {
    when {
      reminder in model.state.value.reminders -> model.removeReminder(reminder)
      NotificationManagerCompat.from(this).areNotificationsEnabled() -> addReminder(reminder)
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
        reminderAwaitingPermission = reminder
        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
      else -> say("Haber verebilmek için telefon ayarlarından bildirimlere izin ver.")
    }
  }

  private fun addReminder(reminder: Reminder) {
    model.addReminder(reminder)
    say("Kalkmadan ${model.state.value.reminderLead} dk önce haber verilecek.")
  }

  private fun openKeyPage() {
    try {
      startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
    } catch (_: ActivityNotFoundException) {
      say("Tarayıcı bulunamadı. Adres: aistudio.google.com/apikey")
    }
  }

  private fun say(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

  /** Her çekim aynı geçici dosyanın üstüne yazılır; fotoğraf galeriye eklenmez. */
  private fun cameraPhoto(): Uri {
    val folder = cacheDir.resolve("photos").apply { mkdirs() }
    return FileProvider.getUriForFile(this, "$packageName.photos", folder.resolve("tabela.jpg"))
  }

  /** Uygulama açıkken widget'a dokunuldu. */
  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    intent.getStringExtra(ROUTE_ID)?.let(model::openRoute)
  }

  override fun onStart() {
    super.onStart()
    model.refreshReminders()
  }

  /** Yönler, sıra ya da renk sınırları değişmiş olabilir; kullanıcı ana ekrana döndüğünde widget güncel olsun. */
  override fun onPause() {
    super.onPause()
    TrainWidget.refresh(this)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    val preferences = getPreferences(MODE_PRIVATE)
    val firstRoute = intent.getStringExtra(ROUTE_ID) ?: preferences.getString(LAST_ROUTE, null)

    setContent {
      SignTheme {
        val state by model.state.collectAsStateWithLifecycle()
        val now = rememberNow()
        val minute by remember { derivedStateOf { now.value.truncatedTo(ChronoUnit.MINUTES) } }
        var editing by remember { mutableStateOf<Route?>(null) }
        var planning by rememberSaveable { mutableStateOf(false) }
        var pickingFor by remember { mutableStateOf<Route?>(null) }
        var askAiKey by remember { mutableStateOf(false) }
        val scan = state.scan
        // Widget'tan ya da bildirimden gelen trenini görmek ister; tanıtım bir sonraki açılışa kalır.
        var showTour by rememberSaveable { mutableStateOf(!preferences.getBoolean(TOUR_SEEN, false) && !intent.hasExtra(ROUTE_ID)) }
        var lightPage by remember { mutableStateOf(false) }
        // Kontrol ve düzenleme ekranları beyazdır; saat ve pil simgeleri üstünde koyu olmalı.
        val lightScreen = lightPage || scan is ScanState.Review || scan is ScanState.Stations || planning || editing != null || showTour
        LaunchedEffect(lightScreen) {
          WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightScreen
            isAppearanceLightNavigationBars = lightScreen
          }
        }
        RoutePager(
          routes = state.routes,
          now = { now.value },
          limits = state.limits,
          walks = state.walks,
          stationColors = state.stationColors,
          reminders = state.reminders,
          reminderLead = state.reminderLead,
          onToggleReminder = ::toggleReminder,
          timetable = state.timetable,
          destinations = state.destinations,
          onPickDestination = { pickingFor = it },
          initialRouteId = firstRoute,
          openRouteId = state.openRouteId,
          onRouteOpened = model::routeOpened,
          onReorder = model::reorder,
          onLightPage = { lightPage = it },
          onRouteSettled = { route -> preferences.edit { putString(LAST_ROUTE, route.id) } },
          // Üstte başka bir ekran açıkken ekran okuyucu altta kalanları okumasın.
          modifier = if (scan is ScanState.Review || scan is ScanState.Stations || planning || editing != null || showTour) Modifier.clearAndSetSemantics {} else Modifier,
        ) { scroll, openRoute ->
          HomeScreen(
            scroll = scroll,
            routes = state.routes,
            boardOf = { route -> route.boardAt(minute.dayOfWeek, minute.hour * 60 + minute.minute, state.limits.forWalk(state.walks[route.stationKey])) },
            scan = scan,
            onTakePhoto = { takePhoto.launch(cameraPhoto()) },
            onShowTour = { showTour = true },
            onTryAi = { if (state.hasAiKey && (scan as? ScanState.Failed)?.problem != ScanProblem.BadKey) model.scanWithAi() else askAiKey = true },
            onCancelReading = model::cancelReading,
            onBackToPrevious = model::backToPrevious,
            hasAiKey = state.hasAiKey,
            onForgetAiKey = model::forgetAiKey,
            onPickPhoto = { pickPhoto.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
            onPickPdfs = ::openPdfPicker,
            loadedDays = state.timetable.days,
            onChooseStation = model::chooseStation,
            onPlanTrip = { planning = true },
            onOpenRoute = openRoute,
            onEditRoute = { editing = it },
            onMoveRoute = model::move,
            limits = state.limits,
            onShiftLimits = model::shiftLimits,
            walks = state.walks,
            stationColors = state.stationColors,
            onShiftWalk = model::shiftWalk,
            reminderLead = state.reminderLead,
            onShiftReminderLead = model::shiftReminderLead,
          )
        }
        if (scan is ScanState.Review) {
          ReviewScreen(
            scan = scan,
            savedRoutes = state.routes,
            onSave = model::saveScan,
            onCancel = model::closeScan,
            onTryAi = { if (state.hasAiKey) model.scanWithAi() else askAiKey = true },
          )
        }
        if (scan is ScanState.Stations) {
          StationScreen(scan.timetable, state.routes, onPick = model::addStation, onAddPdf = ::openPdfPicker, onLeave = model::closeScan)
        }
        pickingFor?.let { route ->
          StationDialog(
            title = "Nerede ineceksin?",
            stations = remember(route, state.timetable) { state.timetable.destinationsOf(route) },
            selected = state.destinations[route.id],
            onPick = { station ->
              model.setDestination(route.id, station)
              pickingFor = null
            },
            onDismiss = { pickingFor = null },
            onClear = {
              model.setDestination(route.id, null)
              pickingFor = null
            },
          )
        }
        if (planning) {
          val route = state.routes.firstOrNull { state.destinations[it.id] != null } ?: state.routes.firstOrNull()
          TripScreen(
            timetable = state.timetable,
            startFrom = route?.let { saved -> state.timetable.stations.find { saved.isAt(it) } },
            startTo = route?.let { state.destinations[it.id] },
            isWeekend = minute.dayOfWeek >= DayOfWeek.SATURDAY,
            onLeave = { planning = false },
          )
        }
        if (askAiKey) {
          GeminiKeyDialog(
            onGetKey = ::openKeyPage,
            onDone = { key ->
              askAiKey = false
              model.scanWithAi(key)
            },
            onDismiss = { askAiKey = false },
          )
        }
        editing?.let { route ->
          EditScreen(
            route = route,
            otherRoutes = state.routes.filter { it.id != route.id },
            onSave = { changed ->
              model.replace(route, changed)
              editing = null
            },
            onDelete = {
              model.delete(route)
              editing = null
            },
            onCancel = { editing = null },
          )
        }
        if (showTour) {
          TourScreen(
            limits = state.limits,
            onDone = {
              showTour = false
              preferences.edit { putBoolean(TOUR_SEEN, true) }
            },
          )
        }
      }
    }
  }

  companion object {
    /** Açılacak yönün kimliği. */
    private const val ROUTE_ID = "route_id"

    /** Widget'tan ya da bildirimden uygulamayı açar; [routeId] varsa o yönün ekranında. */
    fun open(context: Context, routeId: String?): PendingIntent {
      val intent =
        Intent(context, MainActivity::class.java)
          .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
          .putExtra(ROUTE_ID, routeId)
          // Ek bilgi iki isteği ayırmaya yetmez; adres farklı olmazsa bütün kartlar aynı yönü açar.
          .setData(Uri.fromParts("yon", routeId ?: "", null))
      return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
  }
}
