package com.sonrakitren.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.SpannableString
import android.text.style.RelativeSizeSpan
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.os.BundleCompat
import com.sonrakitren.app.MainActivity
import com.sonrakitren.app.R
import com.sonrakitren.app.schedule.Board
import com.sonrakitren.app.schedule.LimitsStore
import com.sonrakitren.app.schedule.Route
import com.sonrakitren.app.schedule.approachAt
import com.sonrakitren.app.schedule.WalkStore
import com.sonrakitren.app.schedule.boardAt
import com.sonrakitren.app.schedule.forWalk
import com.sonrakitren.app.schedule.stationKey
import com.sonrakitren.app.schedule.savedRoutes
import com.sonrakitren.app.ui.colors
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

private const val TICK = "com.sonrakitren.app.TICK"

/** Ana ekran widget'ı: uygulamadaki sırayla, sığdığı kadar yönün geri sayımı. */
class TrainWidget : AppWidgetProvider() {
  override fun onReceive(context: Context, intent: Intent) {
    super.onReceive(context, intent)
    when (intent.action) {
      TICK,
      Intent.ACTION_TIME_CHANGED,
      Intent.ACTION_TIMEZONE_CHANGED -> refresh(context)
    }
  }

  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

  override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
    refresh(context)

  override fun onDisabled(context: Context) = context.alarms.cancel(tick(context))

  companion object {
    /** Bütün widget'ları şimdiki duruma getirir ve bir sonraki değişikliğe alarm kurar. */
    fun refresh(context: Context) {
      val manager = AppWidgetManager.getInstance(context)
      val ids = manager.getAppWidgetIds(ComponentName(context, TrainWidget::class.java))
      if (ids.isEmpty()) return

      val now = LocalDateTime.now()
      val routes = savedRoutes(context)
      val limits = LimitsStore(context).load()
      val walks = WalkStore(context).load()
      val cards = routes.map { Card(it, it.boardAt(now.dayOfWeek, now.hour * 60 + now.minute, limits.forWalk(walks[it.stationKey])), it.approachAt(now.dayOfWeek, now.toLocalTime().toSecondOfDay())) }
      for (id in ids) manager.updateAppWidget(id, viewsFor(context, manager.getAppWidgetOptions(id), cards))

      val wait = minutesUntilChange(cards.map { it.board })
      if (wait == null) context.alarms.cancel(tick(context)) else schedule(context, now.truncatedTo(ChronoUnit.MINUTES).plusMinutes(wait.toLong()))
    }

    /**
     * RTC telefonu uyandırmaz: ekran kapalıyken bekler, ekran açılınca hemen gelir.
     * Kesin alarm gerekli; diğer türler dakikalarca gecikip yanlış süre gösterebilir.
     */
    private fun schedule(context: Context, time: LocalDateTime) {
      val millis = time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
      val alarms = context.alarms
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
        alarms.setExact(AlarmManager.RTC, millis, tick(context))
      } else {
        alarms.set(AlarmManager.RTC, millis, tick(context))
      }
    }

    private fun tick(context: Context) =
      PendingIntent.getBroadcast(context, 0, Intent(context, TrainWidget::class.java).setAction(TICK), PendingIntent.FLAG_IMMUTABLE)
  }
}

private val Context.alarms
  get() = getSystemService(AlarmManager::class.java)

/** Halkanın ortası ve kenar payıyla tren, dp. */
private const val RING_Y = 24
private const val TRAIN_HEIGHT = 46

private class Card(val route: Route, val board: Board, val approach: Float)

private fun viewsFor(context: Context, options: Bundle, cards: List<Card>): RemoteViews {
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    val sizes = BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
    // Telefon dik ve yatay boyları birlikte verir; hangisi gerekiyorsa sistem onu seçer.
    if (!sizes.isNullOrEmpty()) {
      return RemoteViews(sizes.associateWith { widgetViews(context, it.width.toInt(), it.height.toInt(), cards) })
    }
  }
  // Boy bildirilmediyse widget'ın varsayılan boyu.
  val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 250
  val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 130
  return widgetViews(context, width, height, cards)
}

private fun widgetViews(context: Context, width: Int, height: Int, cards: List<Card>): RemoteViews {
  val widget = RemoteViews(context.packageName, R.layout.widget)
  widget.removeAllViews(R.id.rows)
  if (cards.isEmpty()) {
    val empty = RemoteViews(context.packageName, R.layout.widget_empty)
    empty.setOnClickPendingIntent(R.id.empty, MainActivity.open(context, null))
    widget.addView(R.id.rows, empty)
    return widget
  }
  val grid = widgetGrid(width, height, cards.size)
  val cardWidth = (width - CARD_GAP * (grid.columns - 1)) / grid.columns
  val cardHeight = (height - CARD_GAP * (grid.rows - 1)) / grid.rows
  cards.take(grid.count).chunked(grid.columns).forEachIndexed { index, rowCards ->
    if (index > 0) widget.addView(R.id.rows, RemoteViews(context.packageName, R.layout.widget_gap))
    val row = RemoteViews(context.packageName, R.layout.widget_row)
    row.removeAllViews(R.id.row)
    rowCards.forEachIndexed { column, card ->
      if (column > 0) row.addView(R.id.row, RemoteViews(context.packageName, R.layout.widget_gap))
      row.addView(R.id.row, cardViews(context, card, cardWidth, cardHeight))
    }
    widget.addView(R.id.rows, row)
  }
  return widget
}

private fun cardViews(context: Context, card: Card, width: Int, height: Int): RemoteViews {
  val text = card.board.cardText()
  val colors = card.board.colors()
  val field = colors.field.toArgb()
  val ink = colors.ink.toArgb()
  return RemoteViews(context.packageName, R.layout.widget_card).apply {
    for (id in listOf(R.id.field, R.id.hole, R.id.train_edge)) setInt(id, "setColorFilter", field)
    for (id in listOf(R.id.ring, R.id.road_line, R.id.train_body)) setInt(id, "setColorFilter", ink)
    setInt(R.id.rail, "setColorFilter", colors.rail.toArgb())
    setTextViewText(R.id.station, card.route.station)
    setTextViewText(R.id.direction, "${card.route.direction} yönü")
    setTextViewText(
      R.id.big,
      SpannableString(text.big + text.unit).apply { setSpan(RelativeSizeSpan(0.42f), text.big.length, length, 0) },
    )
    setTextViewText(R.id.caption, text.caption)
    setTextViewText(R.id.following, text.following)
    for (id in listOf(R.id.station, R.id.direction, R.id.big, R.id.caption, R.id.following)) setTextColor(id, ink)
    // Kısa kartta yer, dakikanın büyük kalmasına ayrılır.
    setViewVisibility(R.id.following, if (height >= 175 && text.following.isNotEmpty()) View.VISIBLE else View.GONE)

    // Tren alttan yukarı, halkaya doğru ilerler. Ölçüler widget_card.xml ile aynı.
    val running = if (card.board is Board.Countdown) View.VISIBLE else View.GONE
    setViewVisibility(R.id.train, running)
    setViewVisibility(R.id.road, running)
    val density = context.resources.displayMetrics.density
    val arrived = RING_Y + 13
    val departed = (height - TRAIN_HEIGHT - 6).coerceAtLeast(arrived)
    val top = departed + (arrived - departed) * card.approach
    setViewPadding(R.id.train, 0, (top * density).roundToInt(), 0, 0)
    // Yol, trenin altında biter; kartın boyu birkaç dp farklı çıksa da ucu görünmez.
    setViewPadding(R.id.road, 0, 0, 0, ((height - top - TRAIN_HEIGHT / 2) * density).roundToInt().coerceAtLeast(0))

    setContentDescription(R.id.card, "${card.route.station}, ${card.route.direction} yönü. ${text.spoken}")
    setOnClickPendingIntent(R.id.card, MainActivity.open(context, card.route.id))
  }
}
