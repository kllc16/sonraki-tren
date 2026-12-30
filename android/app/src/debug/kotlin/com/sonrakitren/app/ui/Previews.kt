package com.sonrakitren.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.sonrakitren.app.schedule.SampleRoutes
import com.sonrakitren.app.schedule.parseDepartures
import java.time.LocalDate

/** S22 Ultra ekranı: 1440x3088 piksel. */
private const val S22_ULTRA = "spec:width=384dp,height=823dp,dpi=420"

@Composable
private fun At(time: String, page: Int = 1) =
  RoutePager(
    SampleRoutes,
    now = { LocalDate.of(2026, 12, 21).atStartOfDay().plusMinutes(parseDepartures(time).single().toLong()) },
    initialRouteId = SampleRoutes[page].id,
    home = { _, _ -> },
  )

@Preview(device = S22_ULTRA) @Composable fun Relaxed() = At("18:22", page = 0)
@Preview(device = S22_ULTRA) @Composable fun RelaxedTwoDigits() = At("18:35")
@Preview(device = S22_ULTRA) @Composable fun Ready() = At("18:38")
@Preview(device = S22_ULTRA) @Composable fun Hurry() = At("18:42")
@Preview(device = S22_ULTRA) @Composable fun LeavingNow() = At("18:46")
@Preview(device = S22_ULTRA) @Composable fun LastTrain() = At("23:50")
@Preview(device = S22_ULTRA) @Composable fun Closed() = At("01:15")
@Preview(device = S22_ULTRA, fontScale = 1.5f) @Composable fun HurryLargeFont() = At("18:42")
