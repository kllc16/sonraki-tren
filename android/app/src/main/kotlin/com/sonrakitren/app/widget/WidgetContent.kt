package com.sonrakitren.app.widget

import com.sonrakitren.app.schedule.Board
import com.sonrakitren.app.schedule.CLOSED_WAIT_MINUTES
import com.sonrakitren.app.schedule.Phase

/** Bir kartın yazıları. */
data class CardText(
  val big: String,
  /** [big] yanında küçük yazılan birim. */
  val unit: String,
  val caption: String,
  val following: String,
  /** Ekran okuyucunun söyleyeceği. */
  val spoken: String,
)

fun Board.cardText(): CardText {
  val time = next.time
  val following = if (following.isEmpty()) "" else "Sonra " + following.take(2).joinToString(", ") { it.time }
  return when (this) {
    is Board.Closed -> CardText(time, "", "ilk tren", "", "Seferler bitti, ilk tren $time")
    is Board.Countdown -> {
      val train = if (isLastOfDay) "$time, son tren" else "$time treni"
      when {
        next.minutesUntil == 0 -> CardText("Şimdi", "", train, following, "Şimdi kalkıyor, $train")
        else ->
          CardText(
            big = next.minutesUntil.toString(),
            unit = if (phase == Phase.Hurry) " dk!" else " dk",
            caption = train,
            following = following,
            spoken = "${next.minutesUntil} dakika kaldı, $train",
          )
      }
    }
  }
}

/** Kartlardan ilki kaç dakika sonra değişecek? Seferler bittiyse geri sayım başlayana kadar yenilemeye gerek yok. */
fun minutesUntilChange(boards: List<Board>): Int? =
  boards.minOfOrNull { board ->
    when (board) {
      is Board.Countdown -> 1
      is Board.Closed -> board.next.minutesUntil - CLOSED_WAIT_MINUTES
    }
  }

data class WidgetGrid(val columns: Int, val rows: Int) {
  val count = columns * rows
}

/** Kartların arası; widget_gap.xml ile aynı. */
const val CARD_GAP = 8
private const val MIN_CARD_WIDTH = 120
private const val MIN_CARD_HEIGHT = 130

/** Widget'ın boyuna sığan kart düzeni. Yön azsa boş yer kalmaz, kartlar büyür. */
fun widgetGrid(widthDp: Int, heightDp: Int, routeCount: Int): WidgetGrid {
  val columns = ((widthDp + CARD_GAP) / (MIN_CARD_WIDTH + CARD_GAP)).coerceIn(1, 3).coerceAtMost(routeCount.coerceAtLeast(1))
  val neededRows = (routeCount + columns - 1) / columns
  val rows = ((heightDp + CARD_GAP) / (MIN_CARD_HEIGHT + CARD_GAP)).coerceIn(1, 4).coerceAtMost(neededRows.coerceAtLeast(1))
  return WidgetGrid(columns, rows)
}
