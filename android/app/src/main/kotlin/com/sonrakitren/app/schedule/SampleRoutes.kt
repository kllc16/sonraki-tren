package com.sonrakitren.app.schedule

/**
 * Havadurağı tabelasının fotoğrafından alınan saatler. Tanıtımda ve testlerde kullanılır; gerçek sanılmasın diye
 * kullanıcının listesine eklenmez.
 * Fotoğrafta kenarı kesik olan 17:58-18:58 arası Sincan seferleri 12 dakikalık aralıktan tamamlandı.
 */
val SampleRoutes =
  listOf(
    routeOf(
      station = "Havadurağı",
      direction = "Kayaş",
      minutesOfDay =
        parseDepartures(
          """
          06:12 06:24 06:36 06:48 07:00 07:12 07:24 07:36 07:48 08:00 08:12 08:24 08:36 08:48 09:00 09:12
          09:27 09:42 09:57 10:12 10:27 10:42 10:57 11:12 11:27 11:42 11:57 12:12 12:27 12:42 12:57 13:12
          13:27 13:42 13:57 14:12 14:27 14:42 14:57 15:12 15:27 15:42 15:57 16:09 16:21 16:33 16:45 16:57
          17:09 17:21 17:33 17:45 17:57 18:09 18:21 18:33 18:45 18:57 19:12 19:27 19:42 19:57 20:12 20:27
          20:42 20:57 21:12 21:27 21:42 22:12 22:42 23:12 23:42
          """
        ).map { it % MINUTES_PER_DAY },
    ),
    routeOf(
      station = "Havadurağı",
      direction = "Sincan",
      minutesOfDay =
        parseDepartures(
          """
          06:37 06:49 07:01 07:13 07:25 07:37 07:49 08:01 08:13 08:25 08:37 08:49 09:01 09:13 09:25 09:37
          09:52 10:07 10:22 10:37 10:52 11:07 11:22 11:37 11:52 12:07 12:22 12:37 12:52 13:07 13:22 13:37
          13:52 14:07 14:22 14:37 14:52 15:07 15:22 15:37 15:52 16:07 16:22 16:34 16:46 16:58 17:10 17:22
          17:34 17:46 17:58 18:10 18:22 18:34 18:46 18:58 19:10 19:22 19:37 19:52 20:07 20:22 20:37 20:52
          21:07 21:22 21:37 21:52 22:07 22:37 23:07 23:37 00:07
          """
        ).map { it % MINUTES_PER_DAY },
    ),
  )
