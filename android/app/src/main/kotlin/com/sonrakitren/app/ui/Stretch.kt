package com.sonrakitren.app.ui

import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.ui.unit.Velocity
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Listelerin kenarda esnemesi. Compose, esneyen kenarı kaydırma bittikten sonra bırakır; kaydırma yarıda kesilirse o
 * adıma hiç gelinmez, kenar tutulu kalır ve ekran durmadan yeniden çizilip pili yer. Burada kesilince de bırakılır.
 */
private class ReleasingStretch(private val platform: OverscrollEffect) : OverscrollEffect by platform {
  override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
    try {
      platform.applyToFling(velocity, performFling)
    } catch (e: CancellationException) {
      withContext(NonCancellable) { platform.applyToFling(Velocity.Zero) { Velocity.Zero } }
      throw e
    }
  }
}

internal data class ReleasingStretchFactory(private val platform: OverscrollFactory) : OverscrollFactory {
  override fun createOverscrollEffect(): OverscrollEffect = ReleasingStretch(platform.createOverscrollEffect())
}
