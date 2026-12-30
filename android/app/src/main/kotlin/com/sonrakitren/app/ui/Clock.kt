package com.sonrakitren.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay

/** Saniyesine kadar şimdiki zaman. Uygulama ekrandayken her saniye başında yenilenir, arka planda durur. */
@Composable
fun rememberNow(): State<LocalDateTime> {
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  return produceState(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS), lifecycle) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
      while (true) {
        val now = LocalDateTime.now()
        value = now.truncatedTo(ChronoUnit.SECONDS)
        delay(1_000L - now.nano / 1_000_000)
      }
    }
  }
}
