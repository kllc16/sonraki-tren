# Sonraki Tren

**English** | [Türkçe](README.tr.md)

An Android app that answers one question at a glance: **how many minutes until the next train?**

Take a photo of the timetable at your station. The app reads the departure times on the device and turns each direction into a full-screen countdown.

<p>
  <img src="docs/screenshots/green.png" width="24%" alt="Green countdown screen: 11 minutes until the next train">
  <img src="docs/screenshots/yellow.png" width="24%" alt="Yellow countdown screen: 7 minutes until the next train">
  <img src="docs/screenshots/red.png" width="24%" alt="Red countdown screen: last 4 minutes">
  <img src="docs/screenshots/overview.png" width="24%" alt="Overview panel showing every saved direction along a winding line">
</p>
<p>
  <img src="docs/screenshots/home.png" width="24%" alt="Home screen listing the saved directions">
  <img src="docs/screenshots/review.png" width="24%" alt="Review screen with the departure times read from a photo">
  <img src="docs/screenshots/widget.png" width="24%" alt="Home screen widget with two countdowns">
  <img src="docs/screenshots/tour.png" width="24%" alt="First step of the interactive tour">
</p>

The interface is in Turkish. The app was designed around the timetable signs of Ankara's Sincan–Kayaş commuter line.

## Features

- **Photo to timetable.** Reads both directions from one photo, including tilted, rotated and cropped ones. You review the times before saving.
- **PDF to timetable.** Pick TCDD's weekday and weekend Başkentray PDFs together, then pick your station. Loading a new PDF also refreshes the stations you saved.
- **Glanceable countdown.** Green, yellow and red show whether you can take your time or need to hurry. The limits are adjustable.
- **Arrival time.** Pick where you get off to see when each train arrives there. The "Yetişmem gerek" screen tells you the latest train that gets you there by a given time. Both need the PDF timetable.
- **Walking time.** Set how long it takes to reach a station and its colours follow that instead.
- **Overview panel.** Pull down to see every direction at once, tap to open one, hold and drag to reorder.
- **Home screen widget** that updates every minute without waking the phone.
- **Reminders.** Tap the bell next to a train to be notified before it leaves.
- **Separate weekday and weekend timetables**, and correct handling of trains after midnight.

## How the photo reading works

Text recognition alone is not enough: glare, folds and cropped edges leave some times incomplete or wrong.

1. **ML Kit** finds the text and its position, on the device. Sideways and upside-down photos are turned and read again.
2. [`TimetableParser`](android/app/src/main/kotlin/com/sonrakitren/app/scan/TimetableParser.kt) groups the times into columns and the columns into directions. Each row is compared only with the one above it, so a tilted photo does not break a column.
3. [`SequenceSolver`](android/app/src/main/kotlin/com/sonrakitren/app/scan/SequenceSolver.kt) repairs what is missing. Timetables run at regular intervals (12, 12, 12, 15, 15…), so it searches for the sequence with the fewest interval changes, using dynamic programming. Changing a digit that was read has a cost, so clear readings are left alone.
4. Times that were filled in or corrected are highlighted on the review screen.

On the photo used during development, 6 of the 146 departures could not be read clearly. All 146 were correct after this step.

For layouts the parser cannot handle, there is an optional Gemini fallback. It runs only when you tap it and needs your own API key.

## How the PDF reading works

The text is already in the PDF, so nothing is guessed. PdfBox-Android returns the words with their positions and [`PdfTimetableParser`](android/app/src/main/kotlin/com/sonrakitren/app/scan/PdfTimetableParser.kt) maps rows to stations and columns to trains. If a cell is missing, the station lists differ or a time runs backwards, the file is rejected. The result is stored on the phone as `tarife.json`, so adding another station does not need the PDF again.

## Privacy

- There is no account and no app server. Timetables are stored on the phone.
- Photos and PDFs are read on the device. A photo is sent to Google only if you choose the Gemini fallback, and it is re-encoded first so that location metadata is removed.
- The Gemini key is stored in the app's private storage and excluded from backups.
- ML Kit may send usage statistics to Google.

## Built with

Kotlin, Jetpack Compose, ML Kit Text Recognition, PdfBox-Android, RemoteViews (widget), AlarmManager (reminders) and Gradle with R8.

## Build and run

You need JDK 21 and the Android SDK (platform 37). The app runs on Android 10 and later.

```bash
cd android
./gradlew :app:assembleDebug        # build the app
./gradlew :app:installDebug         # install on a connected device
./gradlew :app:testDebugUnitTest    # unit tests
./gradlew :app:connectedDebugAndroidTest   # UI tests, needs a device or an emulator
```

If Gradle cannot find the SDK, set `ANDROID_HOME` or open the `android` folder in Android Studio.

The release build is signed with the local debug key because the app is not published on a store. Use your own key if you distribute it.

## Project structure

```
android/app/src/
  main/kotlin/com/sonrakitren/app/
    scan/       photo reading, timetable parsing, Gemini fallback
    schedule/   routes, countdown logic, storage
    ui/         Compose screens, pager and overview panel
    widget/     home screen widget
    reminder/   notifications
  test/         unit tests
  androidTest/  UI and gesture tests
  sharedTest/   fake Gemini server used by both
```

Code comments are in Turkish.

## Known limitations

- The app shows the timetable you added. If the operator changes it, take a new photo or load the new PDF.
- PDF reading only knows the layout of TCDD's Başkentray table.
- Public holidays are not recognised.
- Signs that list only minutes next to each hour are not read by the on-device parser.
- Tested on a Galaxy S22 Ultra and an emulator with Android 16, and on an OPPO Reno4 Lite with Android 12.

## License

[MIT](LICENSE). The Bricolage Grotesque font is licensed separately under the [SIL Open Font License](android/app/src/main/assets/bricolage-lisans.txt).

This is an independent project and is not affiliated with any railway operator.
