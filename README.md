# Widget Planner

Standalone Android app (Kotlin + Jetpack Compose) with an in-app dashboard, a 24-hour planner and six home-screen widgets. App ID: `com.gonatice.widgetplanner`. This project is separate from Home Rhythm and shares no code or IDs with it.

| Widget | What it does |
|---|---|
| Clock | Resizable. Font, weight, size, text/background colour, opacity, 12/24 h, date. Each clock keeps its own settings. |
| Today's plan | The rest of today's events. Tap it to open the planner. |
| Music | Spotify / YouTube Music / any active player: song, artist, art, prev/play/next, open-app button. |
| Gmail shortcuts | Open Inbox and Compose Email (Gmail first, then fallbacks). No sign-in in this app. |
| Weather | City, temperature, conditions, high/low. °C by default. Shows cached data with its update time when offline. |
| Google + Claude search | A search box that sends the query to Google or claude.ai. Left empty, it opens the Google or Claude app. |

## Build

Requirements: Android Studio (Ladybug 2024.2 or newer) with Android SDK 35, JDK 17+.

1. Unzip and open the `WidgetPlanner` folder in Android Studio (**File → Open**).
2. Let Gradle sync. It downloads Gradle 8.11.1, AGP 8.7.3, Kotlin 2.1.0 and the Compose BOM 2024.12.01. If Studio offers an AGP upgrade, you can accept it.
3. **Build → Build App Bundle(s) / APK(s) → Build APK(s)**, or run from a terminal:
   ```
   gradlew.bat assembleDebug        (Windows)
   ./gradlew assembleDebug          (macOS/Linux)
   gradlew.bat testDebugUnitTest    (planner logic tests)
   ```
4. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Install on the Legion Y700

- **USB:** turn on Developer options → USB debugging, then run `adb install -r app\build\outputs\apk\debug\app-debug.apk` (or press Run in Studio).
- **File:** copy the APK to the tablet, open it in Files, and allow "Install unknown apps" for that file manager.

## Add widgets

- **In the app:** Widgets tab → **Add to home screen**. If the launcher supports in-app pinning, it shows a confirmation prompt.
- **From the launcher:** long-press an empty spot on the home screen → Widgets → *Widget Planner* → drag a widget onto the screen.
- **Resize:** long-press a placed widget and drag its handles.
- **Edit a clock:** tap it, or use the clock list under Widgets → Clock. On Android 12+ you can also long-press it → Reconfigure, if your launcher offers that.

## How the widget behaviour matches the Android docs

- **Sizing:** each provider sets `targetCellWidth/Height` (Android 12+), `minWidth/minHeight` (older versions), `minResizeWidth/Height` and `maxResizeWidth/Height`. Layouts come from `RemoteViews(Map<SizeF, RemoteViews>)`, built for the sizes in `OPTION_APPWIDGET_SIZES`. When the launcher doesn't report sizes, the code falls back to the min/max width and height options (portrait = minW × maxH, landscape = maxW × minH), as the *Flexible widget layouts* guide describes.
- **Clock refresh:** `updatePeriodMillis` can't be shorter than 30 minutes, so the time and date use `TextClock`, which the launcher keeps live itself. The app only redraws a clock when you change its settings or resize it.
- **Planner refresh:** redraws immediately after every edit, plus every 30 minutes (the platform minimum) so finished events drop off and the day rolls over.
- **Weather refresh:** `updatePeriodMillis=0`. WorkManager runs an hourly job that needs a network connection, which is the documented approach. Battery optimisation can delay it.
- **Configuration:** the clock declares a configure activity with `widgetFeatures="reconfigurable"`. The activity sets `RESULT_CANCELED` first, saves the settings, updates the widget itself, then returns `RESULT_OK` with the widget ID.
- **Pinning:** the app checks `isRequestPinAppWidgetSupported()`, then calls `requestPinAppWidget()` with a mutable success-callback `PendingIntent`, so the launcher can add the widget ID. If pinning is unsupported, the app shows widget-picker instructions instead.
- **Music:** `MediaSessionManager.getActiveSessions()` needs an enabled `NotificationListenerService`, so the app asks you to grant Notification access and explains why on screen. Without it, the widget still opens the selected music app.

## Behaviour that depends on the launcher (test on the Y700)

- Whether **Add to home screen** shows a prompt, and whether the launcher sends the pin callback.
- Whether the launcher opens the clock's configure screen when the clock is placed or pinned, and whether it offers **Reconfigure**.
- The real cell sizes, and whether the launcher reports `OPTION_APPWIDGET_SIZES` (this affects how text fits after resizing).
- Whether the launcher applies `TextClock` font families (thin, condensed, serif, casual, cursive) the same way the preview does.
- How Lenovo's battery management treats the hourly WorkManager weather job.
