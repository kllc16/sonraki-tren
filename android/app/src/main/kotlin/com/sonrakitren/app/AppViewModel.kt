package com.sonrakitren.app

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sonrakitren.app.reminder.DEFAULT_LEAD
import com.sonrakitren.app.reminder.Reminder
import com.sonrakitren.app.reminder.ReminderStore
import com.sonrakitren.app.reminder.syncReminders
import com.sonrakitren.app.scan.GeminiClient
import com.sonrakitren.app.scan.GeminiKeyStore
import com.sonrakitren.app.scan.PdfReader
import com.sonrakitren.app.scan.PhotoReader
import com.sonrakitren.app.scan.ScanException
import com.sonrakitren.app.scan.ScanProblem
import com.sonrakitren.app.scan.ScannedTable
import com.sonrakitren.app.schedule.ColorLimits
import com.sonrakitren.app.schedule.Days
import com.sonrakitren.app.schedule.DestinationStore
import com.sonrakitren.app.schedule.LimitsStore
import com.sonrakitren.app.schedule.Route
import com.sonrakitren.app.schedule.StationColorStore
import com.sonrakitren.app.schedule.Timetable
import com.sonrakitren.app.schedule.TimetableStore
import com.sonrakitren.app.schedule.WalkRange
import com.sonrakitren.app.schedule.WalkStore
import com.sonrakitren.app.schedule.moved
import com.sonrakitren.app.schedule.ordered
import com.sonrakitren.app.schedule.routeStore
import com.sonrakitren.app.schedule.routesFor
import com.sonrakitren.app.schedule.savedRoutes
import com.sonrakitren.app.schedule.stationKey
import com.sonrakitren.app.schedule.withScanned
import com.sonrakitren.app.schedule.withTimetable
import com.sonrakitren.app.schedule.withUpdated
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ScanState {
  data object Idle : ScanState

  data class Reading(val byAi: Boolean = false) : ScanState

  /** [previous]: yapay zekâ denenmeden önce telefonun okuduğu; kullanıcı ona dönebilir. */
  data class Failed(val problem: ScanProblem, val previous: Review? = null) : ScanState

  /** Tablolar sırayla onaylanır; [station] bir öncekinde yazılan durak adıdır. */
  data class Review(val tables: List<ScannedTable>, val byAi: Boolean = false, val station: String = "") : ScanState

  /** PDF tarifesinden durak seçiliyor. */
  data class Stations(val timetable: Timetable) : ScanState
}

data class AppState(
  val routes: List<Route>,
  val limits: ColorLimits = ColorLimits(),
  /** Durağa yürüme süreleri, [stationKey] ile. */
  val walks: Map<String, Int> = emptyMap(),
  /** Durakların renk sıraları, [stationKey] ile. */
  val stationColors: Map<String, Int> = emptyMap(),
  val reminders: Set<Reminder> = emptySet(),
  /** Trenden kaç dakika önce haber verileceği. */
  val reminderLead: Int = DEFAULT_LEAD,
  val hasAiKey: Boolean = false,
  /** PDF'ten okunan hat. Yüklüyse yeni durak PDF seçmeden eklenebilir. */
  val timetable: Timetable = Timetable(),
  /** Yönlerde inilecek duraklar, [Route.id] ile. */
  val destinations: Map<String, String> = emptyMap(),
  val scan: ScanState = ScanState.Idle,
  /** Kayıttan sonra açılacak yön. */
  val openRouteId: String? = null,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
  private val store = routeStore(application)
  private val reader = PhotoReader(application)
  private val pdfReader = PdfReader(application)
  private val timetableStore = TimetableStore(application.filesDir.resolve("tarife.json"))
  private val keyStore = GeminiKeyStore(application)
  /** Testte sahte sunucuya bağlanır. */
  internal var gemini = GeminiClient()
  private var photo: Uri? = null
  private var job: Job? = null
  private var beforeReading: ScanState.Review? = null
  private val limitsStore = LimitsStore(application)
  private val walkStore = WalkStore(application)
  private val destinationStore = DestinationStore(application)
  private val reminderStore = ReminderStore(application)
  private val colorStore = StationColorStore(application)
  private val _state = MutableStateFlow(savedRoutes(application).let { AppState(routes = it, stationColors = colorStore.colorsFor(it), limits = limitsStore.load(), walks = walkStore.load(), hasAiKey = keyStore.load() != null, timetable = timetableStore.load(), destinations = destinationStore.load()) })
  val state: StateFlow<AppState> = _state.asStateFlow()

  fun scan(photo: Uri) {
    this.photo = photo
    startReading(ScanState.Reading()) {
      val directions = reader.read(photo)
      if (directions.isEmpty()) throw ScanException(ScanProblem.NoTimes)
      ScanState.Review(listOf(ScannedTable(directions)))
    }
  }

  /** Dosyaların hepsi okunmadan hiçbir şey değişmez; biri tanınmazsa eski tarife olduğu gibi kalır. */
  fun importPdfs(files: List<Uri>) {
    if (files.isEmpty()) return
    photo = null
    startReading(ScanState.Reading()) {
      val new = files.fold(Timetable()) { read, file -> read + pdfReader.read(file) }
      val all = _state.value.timetable + new
      timetableStore.save(all)
      changeRoutes { it.withTimetable(new) }
      _state.update { it.copy(timetable = all) }
      ScanState.Stations(all)
    }
  }

  /** Kayıtlı tarifeden durak seçtirir. */
  fun chooseStation() = _state.update { if (it.timetable.isEmpty) it else it.copy(scan = ScanState.Stations(it.timetable)) }

  fun setDestination(routeId: String, station: String?) {
    destinationStore.save(routeId, station)
    _state.update { it.copy(destinations = destinationStore.load()) }
  }

  fun addStation(station: String) {
    val timetable = (_state.value.scan as? ScanState.Stations)?.timetable ?: return
    val new = timetable.routesFor(station, _state.value.routes)
    changeRoutes { it.withUpdated(new) }
    _state.update { it.copy(scan = ScanState.Idle, openRouteId = new.firstOrNull()?.id) }
  }

  /** Son fotoğrafı Gemini'ye gönderir. [newKey] verilmişse önce o kaydedilir. */
  fun scanWithAi(newKey: String? = null) {
    if (newKey != null) {
      keyStore.save(newKey)
      _state.update { it.copy(hasAiKey = true) }
    }
    val key = keyStore.load() ?: return
    val photo = photo ?: return closeScan()
    val previous = previousReading()
    startReading(ScanState.Reading(byAi = true), previous) { ScanState.Review(gemini.read(reader.jpeg(photo), key), byAi = true) }
  }

  fun forgetAiKey() {
    keyStore.clear()
    _state.update { it.copy(hasAiKey = false) }
  }

  private fun previousReading(): ScanState.Review? =
    when (val scan = _state.value.scan) {
      is ScanState.Review -> scan
      is ScanState.Failed -> scan.previous
      else -> null
    }

  private fun startReading(reading: ScanState.Reading, previous: ScanState.Review? = null, read: suspend () -> ScanState) {
    job?.cancel()
    beforeReading = previous
    _state.update { it.copy(scan = reading) }
    job =
      viewModelScope.launch {
        val result =
          try {
            read()
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            Log.w("SonrakiTren", "Tarife okunamadı", e)
            ScanState.Failed((e as? ScanException)?.problem ?: ScanProblem.Unreadable, previous)
          }
        _state.update { it.copy(scan = result) }
      }
  }

  /** Uzun süren okumadan vazgeçince, varsa telefonun kendi okuduğuna dönülür. */
  fun cancelReading() {
    job?.cancel()
    _state.update { it.copy(scan = beforeReading ?: ScanState.Idle) }
  }

  fun backToPrevious() = _state.update { it.copy(scan = previousReading() ?: ScanState.Idle) }

  @VisibleForTesting internal fun showForTest(scan: ScanState) = _state.update { it.copy(scan = scan) }

  fun closeScan() = _state.update { it.copy(scan = ScanState.Idle) }

  fun saveScan(new: List<Route>, days: Days) {
    val routes = _state.value.routes.withScanned(new, days)
    store.save(routes)
    _state.update { state ->
      val waiting = (state.scan as? ScanState.Review)?.tables.orEmpty().drop(1)
      val next = if (waiting.isEmpty()) ScanState.Idle else (state.scan as ScanState.Review).copy(tables = waiting, station = new.firstOrNull()?.station.orEmpty())
      state.copy(routes = routes, stationColors = colorStore.colorsFor(routes), scan = next, openRouteId = new.firstOrNull()?.id)
    }
    refreshReminders()
  }

  fun replace(old: Route, new: Route) {
    // Yönün adı değişirse kurulu hatırlatmalar da onunla gitsin.
    if (new.id != old.id) reminderStore.save(reminderStore.load().map { if (it.routeId == old.id) it.copy(routeId = new.id) else it }.toSet())
    // Durağın adı düzeltilince yürüme süresi kaybolmasın.
    val walks = _state.value.walks
    if (new.stationKey !in walks) walks[old.stationKey]?.let { setWalk(new.stationKey, it) }
    colorStore.rename(old.stationKey, new.stationKey)
    if (new.id != old.id) {
      _state.value.destinations[old.id]?.let { setDestination(new.id, it) }
      setDestination(old.id, null)
    }
    changeRoutes { routes -> routes.map { if (it.id == old.id) new else it } }
  }

  fun delete(route: Route) = changeRoutes { routes -> routes.filter { it.id != route.id } }

  fun move(route: Route, by: Int) = changeRoutes { it.moved(route.id, by) }

  fun reorder(ids: List<String>) = changeRoutes { it.ordered(ids) }

  private fun changeRoutes(change: (List<Route>) -> List<Route>) {
    val routes = change(_state.value.routes)
    store.save(routes)
    _state.update { it.copy(routes = routes, stationColors = colorStore.colorsFor(routes)) }
    refreshReminders()
  }

  /** Vakti gelen ya da treni tarifeden çıkan hatırlatmalar düşer. */
  fun refreshReminders() {
    syncReminders(getApplication())
    _state.update { it.copy(reminders = reminderStore.load(), reminderLead = reminderStore.lead) }
  }

  fun addReminder(reminder: Reminder) = changeReminders { it + reminder }

  fun removeReminder(reminder: Reminder) = changeReminders { it - reminder }

  private fun changeReminders(change: (Set<Reminder>) -> Set<Reminder>) {
    reminderStore.save(change(reminderStore.load()))
    refreshReminders()
  }

  fun shiftReminderLead(by: Int) {
    reminderStore.lead += by
    refreshReminders()
  }

  /** Fark alır, hazır değer değil: arka arkaya hızlı dokunuşların hiçbiri kaybolmaz. */
  fun shiftLimits(yellowBy: Int, redBy: Int) {
    val limits = _state.value.limits.shifted(yellowBy, redBy)
    limitsStore.save(limits)
    _state.update { it.copy(limits = limits) }
  }

  fun shiftWalk(station: String, by: Int) {
    val minutes = (_state.value.walks[station] ?: 0) + by
    if (minutes in WalkRange) setWalk(station, minutes)
  }

  private fun setWalk(station: String, minutes: Int) {
    walkStore.save(station, minutes)
    _state.update { it.copy(walks = walkStore.load()) }
  }

  /** Widget'ta dokunulan yönü açar; yön bu arada silindiyse bir şey yapmaz. */
  fun openRoute(id: String) = _state.update { state -> if (state.routes.any { it.id == id }) state.copy(openRouteId = id) else state }

  fun routeOpened() = _state.update { it.copy(openRouteId = null) }
}
