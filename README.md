<div align="center">

<img src="docs/assets/logo.png" alt="YourHour Logo" width="120" />

# YourHour

*"You will never have this day again."*

A mindful screen time tracker, app-limit enforcer, Pomodoro focus timer, and daily habit & task companion for Android.

[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Android API](https://img.shields.io/badge/API-26%2B%20(Target%2036)-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com/about)
[![License: MIT](https://img.shields.io/badge/License-MIT-E07A5F?style=for-the-badge)](LICENSE)

</div>

---

## Overview

**YourHour** helps you understand how you spend time on your phone, enforce healthy boundaries with per-app limits and gentle break alerts, stay locked in with an animated Pomodoro flip clock, and organize your daily prayers, habits, and reminders — all stored **100% locally** on your device with no accounts, analytics SDKs, or cloud tracking.

---

## Features

### Home — Screen Time at a Glance
- Today's total foreground screen time across all apps (with exact hours & minutes)
- Interactive 7-day bar chart comparing today against your weekly average
- Tap any day bar to inspect that day's usage
- Top 3 most-used apps + expandable full app list with color-coded intensity indicators

### Statistics — Deep Usage Insights
- **Today's Summary**: Total time, most-used app, active app count, and daily goal breach alert
- **Weekly & Monthly Comparisons**: This week vs. last week and this month vs. last month with percentage deltas
- **Today vs. Yesterday**: Side-by-side comparison bar card with baseline handling
- **Yearly Summary**: Cumulative days and hours spent on your phone this year
- **Today's Breakdown**: Morning (`4:45 AM – 11:00 AM`), Afternoon (`11:00 AM – 6:00 PM`), and Night (`6:00 PM – 4:45 AM`) computed from Android `UsageEvents` (handling multi-app switching and screen-off/lock events)

### Goals & Per-App Limits
- Configurable daily screen time goal (`1h – 10h`) with an animated semi-circular progress arc and draft/save state
- Per-app daily time limits with real app icons, live progress bars, edit/remove actions, and color-coded status (`80%` near limit, `100%` exceeded)
- Background notifications triggered at **50%**, **80%**, and **100%** of any configured app limit (deduplicated once per day)

### Focus — Pomodoro & Ambient Flip Clock
- **Session Timer**: 3D two-stage flip clock (`MM:SS`) with `25m` Focus → `5m` Short Break → `15m` Long Break (every 4 sessions), wall-clock anchored via `SystemClock.elapsedRealtime()` so timers never drift across tab switches
- **Ambient Clock**: Live `HH:MM` + seconds flip clock with full current date display
- Completion notifications, cycle tracking, and `Start / Pause / Reset / Skip / Reset Cycle` controls

### Life — Habits, Prayers & To-Do Reminders
- **Habits & Prayer Tracker**: Daily discipline progress ring, 5 daily prayers (`Fajr`, `Dhuhr`, `Asr`, `Maghrib`, `Isha`), built-in morning routine, customizable daily habits (emoji + name, JSON-backed), and consecutive-day streak tracking with same-day idempotency & undo support
- **To-Do & Reminders**: Task list with a custom 12-hour AM/PM time picker, exact/fallback `AlarmManager` scheduling, alarm cancellation on completion or deletion, and automatic reboot rescheduling via `BootReceiver`

### Background Monitoring (`VacationNoticeService`)
- Persistent foreground service running on a low-importance status channel
- **45-minute continuous-use break reminder** using `UsageEvents` and interactive/keyguard state
- **Daily goal alerts** at `50%`, `80%` (with exact remaining hours & minutes), and `100%`
- **Per-app limit alerts** matching configured `AppLimitManager` thresholds
- **Midnight reset** persisted by ISO date (`LocalDate`), resetting daily alert flags even if the process restarts

---

## Architecture & Tech Stack

- **Language:** Kotlin `2.2.10` (JVM 21 toolchain, AGP `9.2.1` built-in Kotlin)
- **UI:** Jetpack Compose (`BOM 2026.02.01`) + Material 3 with a unified cozy terracotta & sand dark theme
- **State Management:** Hoisted `YourHourViewModel` (`AndroidViewModel` + `StateFlow`) keeping timer, stats, and scroll states intact across navigation and off the UI thread (`Dispatchers.IO`)
- **Persistence:** Jetpack DataStore Preferences (`goals`, `limits`, `habits`, `todos`) + JSON-serialized `CustomHabitStore`
- **Usage & Scheduling:** `UsageStatsManager`, `UsageEvents`, `AlarmManager`, `NotificationCompat`, Foreground Service (`specialUse`)
- **Testing & Release:** JUnit 4 unit tests (`org.json` JVM test support) + R8 minification & resource shrinking

### Project Structure

```text
yourHour/
├── docs/
│   └── assets/
│       └── logo.png
├── gradle/
│   ├── libs.versions.toml
│   ├── gradle-daemon-jvm.properties
│   └── wrapper/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── ic_launcher-playstore.png
│       │   ├── res/                         # Adaptive/monochrome icons, dark theme, strings, backup rules
│       │   └── java/com/example/yourhour/
│       │       ├── MainActivity.kt          # Entry point, lifecycle permission observer, 5-tab navigation
│       │       ├── YourHourViewModel.kt     # Hoisted state & background dispatch for all features
│       │       ├── UsageStatsCalculator.kt  # Deduplicated daily/weekly/monthly/yearly & UsageEvents queries
│       │       ├── TimeMath.kt              # Pure duration, fractional-hour, and goal-percentage math
│       │       ├── PermissionUtils.kt       # Usage access, POST_NOTIFICATIONS, safe FGS starter
│       │       ├── GoalManager.kt           # Daily screen-time goal (DataStore)
│       │       ├── AppLimitManager.kt       # Per-app daily limits (DataStore)
│       │       ├── HabitManager.kt          # Daily habits, prayers & streak snapshot logic (DataStore)
│       │       ├── CustomHabitStore.kt      # JSON custom habit persistence with legacy migration
│       │       ├── TodoManager.kt           # Task & reminder requestCode persistence (DataStore)
│       │       ├── ReminderScheduler.kt     # 12h/24h next-trigger math & AlarmManager wrapper
│       │       ├── ReminderReceiver.kt      # Non-exported BroadcastReceiver for task alarms
│       │       ├── BootReceiver.kt          # Restarts monitoring service & reschedules pending alarms
│       │       ├── NotificationHelper.kt    # Notification channels & deduplicated alert delivery
│       │       ├── VacationNoticeService.kt # Foreground monitoring service (breaks, goals, app limits)
│       │       ├── ui/theme/                # Cozy dark Material 3 palette & typography
│       │       ├── ui/components/           # Reusable avatars, usage rows, comparison cards & dialogs
│       │       └── ui/screens/              # Home, Stats, Goals, Focus, Life, HabitsContent, Permission
│       ├── test/java/com/example/yourhour/  # Unit tests (alarms, time math, streaks, usage & service)
│       └── androidTest/                     # Instrumented Android tests
├── build.gradle.kts
├── settings.gradle.kts
├── LICENSE
└── README.md
```

---

## Screenshots

| Home | Statistics | Goals & Limits |
| :---: | :---: | :---: |
| *Add `docs/screenshots/home.png`* | *Add `docs/screenshots/stats.png`* | *Add `docs/screenshots/goals.png`* |

| Focus Flip Clock | Life & Habits |
| :---: | :---: |
| *Add `docs/screenshots/focus.png`* | *Add `docs/screenshots/life.png`* |

---

## Permissions & Privacy

YourHour processes all screen-time statistics, habits, goals, and reminders **locally on your device**. No data is transmitted to external servers.

| Permission | Purpose |
|---|---|
| `PACKAGE_USAGE_STATS` | Reads app foreground durations and `UsageEvents` from Android `UsageStatsManager` (granted manually by the user in **Settings → Special app access → Usage access**) |
| `POST_NOTIFICATIONS` | Requests runtime permission on Android 13+ to display break, goal, app-limit, focus, and task notifications |
| `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_SPECIAL_USE` | Keeps `VacationNoticeService` (`screen_time_monitor`) running reliably in the background on Android 14+ |
| `SCHEDULE_EXACT_ALARM` | Schedules precise task reminders in the Life tab (with graceful inexact fallback if exact alarms aren't permitted) |
| `RECEIVE_BOOT_COMPLETED` | Restores monitoring and reschedules pending to-do reminders after a device reboot |

Transient daily notification deduplication files (`notif_shown_prefs.xml`, `goal_alert_prefs.xml`) are excluded from Android cloud backup and device transfers.

---

## Getting Started

### Prerequisites
- **JDK 21** (e.g., Eclipse Temurin 21)
- **Android Studio** (supporting AGP `9.2.1` / Gradle `9.4.1`) or Android SDK CLI tools (`compileSdk 36.1`, `minSdk 26`)

### Build & Test via CLI

1. Clone the repository and configure your local Android SDK path in `local.properties` (git-ignored):
   ```properties
   sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
   ```
   *(Or on Linux/macOS: `sdk.dir=/Users/<you>/Library/Android/sdk`)*

2. Build the debug APK:
   ```bash
   ./gradlew assembleDebug
   ```

3. Run the JVM unit tests:
   ```bash
   ./gradlew testDebugUnitTest
   ```

4. Build the R8-minified release APK:
   ```bash
   ./gradlew assembleRelease
   ```

---

## Contributing

Contributions, bug reports, and feature ideas are welcome:

1. Fork the repository
2. Create a feature branch (`git checkout -b feat/your-feature`)
3. Add or update unit tests for any behavioral changes
4. Run `./gradlew testDebugUnitTest assembleDebug` before opening a Pull Request

---

## License

This project is licensed under the **MIT License** — see [LICENSE](LICENSE) for details.
