<div align="center">

<img src="docs/assets/sandhour-hero.svg" alt="Sand Hour Animated Hero Banner" width="100%" />

<br/>

<a href="https://github.com/raselahmed2023/Sand-Hour">
  <img src="https://readme-typing-svg.demolab.com?font=Inter&weight=600&size=18&duration=3200&pause=900&color=E8C59A&center=true&vCenter=true&width=640&height=42&lines=100%25+Offline+Mindful+Screen+Time+%26+App+Limits;Take+a+Breath+Overlay+%26+Floating+Timer+Pill;3D+Flip+Pomodoro+Clock+%26+Jetpack+Glance+Widgets;Astronomical+Prayer+Times+%26+Mood+Insights" alt="Sand Hour Animated Tagline" />
</a>

<p>
  <a href="https://github.com/raselahmed2023/Sand-Hour/actions/workflows/android-ci.yml">
    <img src="https://github.com/raselahmed2023/Sand-Hour/actions/workflows/android-ci.yml/badge.svg" alt="Android CI" />
  </a>
  <a href="https://github.com/raselahmed2023/Sand-Hour/releases">
    <img src="https://img.shields.io/github/v/release/raselahmed2023/Sand-Hour?style=for-the-badge&color=E07A5F&labelColor=1B1817" alt="Latest Release" />
  </a>
  <a href="https://kotlinlang.org">
    <img src="https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=1B1817" alt="Kotlin 2.2.10" />
  </a>
  <a href="https://developer.android.com/compose">
    <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-E07A5F?style=for-the-badge&logo=jetpackcompose&logoColor=white&labelColor=1B1817" alt="Jetpack Compose Material 3" />
  </a>
  <a href="https://developer.android.com/about">
    <img src="https://img.shields.io/badge/API-26%2B%20(Target%2036)-81B29A?style=for-the-badge&logo=android&logoColor=white&labelColor=1B1817" alt="Android API 26+" />
  </a>
  <a href="fastlane/metadata/android/en-US/full_description.txt">
    <img src="https://img.shields.io/badge/F--Droid-FOSS%20Ready-E8C59A?style=for-the-badge&logo=fdroid&logoColor=black&labelColor=1B1817" alt="F-Droid FOSS Ready" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-E07A5F?style=for-the-badge&labelColor=1B1817" alt="MIT License" />
  </a>
</p>

<p>
  <a href="#-why-sand-hour">Why Sand Hour</a> •
  <a href="#-live-ui-preview">Preview</a> •
  <a href="#-features-v120">Features</a> •
  <a href="#%EF%B8%8F-architecture--data-flow">Architecture</a> •
  <a href="#-permissions--privacy">Privacy</a> •
  <a href="#-download--build">Install</a>
</p>

</div>

<img src="docs/assets/sandhour-divider.svg" alt="" width="100%" />

## ⏳ Why Sand Hour?

Most digital wellbeing apps either lock you behind harsh nagging walls, push cloud accounts, or drain your battery with telemetry SDKs. **Sand Hour** takes a calmer path—wrapped in a cozy terracotta & sand dark Material 3 palette designed to feel warm at night and gentle during the day.

| Principle | What Sand Hour Does |
|---|---|
| **Calm Intention Over Guilt** | Replaces harsh blockers with a 5–10s **"Take a Breath"** ring overlay, a 6-tier **Mindful Balance** level, and screen-time diets you opt into willingly. |
| **Zero-Cloud Privacy Pledge** | Declares **zero `INTERNET` permission** and includes **zero Play Services, Firebase, or analytics SDKs**. Every number stays on your phone, and Google cloud backup is switched off. |
| **One Cohesive Daily Rhythm** | Connects screen awareness with **3D Flip Pomodoro Focus**, **100% offline astronomical Prayer Times**, **1-line Mood check-ins**, **Bedtime Wind-Down**, and **Glance Widgets**. |
| **Own Your Data Forever** | Export or restore everything in a validated **JSON backup** or export your history as **CSV** via Android's Storage Access Framework—no storage permissions needed. |

<img src="docs/assets/sandhour-divider.svg" alt="" width="100%" />

## ✨ Live UI Preview

<div align="center">
  <img src="docs/assets/sandhour-showcase.svg" alt="Sand Hour Animated Feature Showcase" width="100%" />
</div>

<br/>

### Screenshots & Motion Demo

| Home & Daily Pulse | Statistics & Timeline | Goals, Diets & Overlays |
| :---: | :---: | :---: |
| *Add `docs/screenshots/home.png`* | *Add `docs/screenshots/stats.png`* | *Add `docs/screenshots/goals.png`* |

| Focus FlipDigit (GIF) | Life, Prayer & Bedtime | Glance Widgets |
| :---: | :---: | :---: |
| *Add `docs/screenshots/focus_flip.gif`* | *Add `docs/screenshots/life.png`* | *Add `docs/screenshots/widgets.png`* |

<img src="docs/assets/sandhour-divider.svg" alt="" width="100%" />

## 🚀 Features (v1.2.0)

> **What's New in v1.2.0:** A new app ID, `io.github.raselahmed2023.sandhour`, ready for Google Play. It installs as a separate app, so [bring your data over](#-download--build) from v1.1.1 or older.
>
> **What's New in v1.1.1:** A signed APK that installs directly, Google cloud backup switched off, prayer times that start from your phone's own time zone, and first-screen help for Android 15's restricted settings.
>
> **What's New in v1.1.0:** Daily pickup counter & longest phone-free break, chronological daily timeline, 6-tier Mindful Balance score, Mindful Challenges, opt-in *"Take a Breath"* overlay & draggable Floating Timer Pill, 100% offline Prayer Times & Wakt alerts, 1-line Mood correlation insights, Bedtime Wind-Down Top 3 planner, 3 Jetpack Glance widgets, SAF JSON/CSV backup & export, GitHub Actions CI/CD, and Fastlane/F-Droid metadata.

<details open>
<summary><b>🏠 Home — Screen Time, Pickups & Daily Pulse</b></summary>

- Today's total foreground screen time across all apps (with exact hours & minutes)
- Interactive 7-day bar chart comparing today against your weekly average (tap any day bar to inspect)
- **Pickups Today & Longest Break**: Tracks daily phone unlocks (`ACTION_USER_PRESENT` + `UsageEvents` keyguard/screen events) and computes the longest phone-free gap of the day
- **Mindful Balance Badge**: 7-day rolling tier badge (*Grounded, Mindful, Balanced, Drifting, Distracted, Overloaded*)
- **1-Line Daily Mood Check-In**: Quick 5-state cozy mood picker (`Calm`, `Good`, `Steady`, `Restless`, `Drained`) with an optional short note
- **Bedtime Wind-Down Banner**: Evening wind-down card during bedtime hours with a 1-tap prompt to plan tomorrow's Top 3 To-Dos
- Top 3 most-used apps + expandable full app list with color-coded intensity indicators

</details>

<details open>
<summary><b>📊 Statistics — Deep Insights & Chronological Timeline</b></summary>

- **Today's Summary, Pickups & Longest Break**: Total time, most-used app, active app count, daily goal breach banner, unlock count, and longest phone-free stretch
- **6-Tier Mindful Balance Card**: Visual 6-tier breakdown computed from 7-day rolling screen time + unlock frequency with clear guidance
- **Mood & Screen Time Correlation Insight**: Once ≥ 3 paired days exist, summarizes average screen time on Calm/Good days vs. Restless/Drained days
- **Chronological Daily Timeline**: Session-by-session timeline built from `UsageEvents` (`ACTIVITY_RESUMED` / `ACTIVITY_PAUSED`), showing app icon, name, start–end time, and duration while merging micro-interruptions `< 15s` and filtering noise `< 10s`
- **Weekly, Yesterday, Monthly & Yearly Comparisons** + Morning (`4:45–11am`), Afternoon (`11am–6pm`), and Night (`6pm–4:45am`) breakdown

</details>

<details open>
<summary><b>🎯 Goals, Mindful Diets & Soft Overlays</b></summary>

- **Daily Goal Arc**: Configurable daily screen time goal (`1h – 10h`) with an animated semi-circular progress arc and draft/save state
- **Mindful Challenges (Screen-Time Diets)**: Local preset diets (*No Socials Before 10 AM*, *Bedtime Phone-Free Hour*, *Under 3h Daily Goal*, *Under 40 Pickups Diet*) with DataStore streak & progress tracking
- **Per-App Limits**: Real app icons, live progress bars, edit/remove controls, and alerts at **50%**, **80%**, and **100%**
- **Mindful Pause Overlay (Opt-In)**: Optional `SYSTEM_ALERT_WINDOW` soft blocker showing a calm *"Take a Breath"* animated breathing ring when a limited app exceeds its limit, offering **"Close & Return Home"** or **"5 More Minutes"** (gracefully falls back to notifications if not granted)
- **Floating Usage Pill (Opt-In)**: Optional compact, draggable session timer pill over tracked/limited apps shifting Warm Sand (`<75%`) → Amber (`75–99%`) → Terracotta Red (`100%+`), cleaning up automatically when the screen turns off

</details>

<details open>
<summary><b>⏱️ Focus — 3D Pomodoro & Ambient Flip Clock</b></summary>

- **Session Timer**: 3D two-stage flip clock (`MM:SS`) with `25m` Focus → `5m` Short Break → `15m` Long Break (every 4 sessions), wall-clock anchored via `SystemClock.elapsedRealtime()` so timers never drift
- **Ambient Clock**: Live `HH:MM` + seconds flip clock with full current date display
- Completion notifications, cycle tracking, and `Start / Pause / Reset / Skip / Reset Cycle` controls

</details>

<details open>
<summary><b>🕌 Life — Habits, Offline Prayer Times & Bedtime Planner</b></summary>

- **Offline Auto Prayer Times**: 100% offline astronomical prayer calculation (Karachi, MWL, ISNA, Umm al-Qura, Egyptian) with city presets (starting from your phone's time zone), manual coordinates, Hanafi/Shafi Asr toggle, Next Prayer countdown, and optional gentle Wakt reminder notifications
- **Habits & Prayer Tracker**: Daily discipline progress ring, 5 daily prayers, built-in morning routine, customizable daily habits (JSON-backed), and consecutive-day streak tracking with same-day idempotency & undo
- **To-Do & Bedtime Top 3 Planner**: Task list with 12-hour AM/PM time picker, exact/fallback `AlarmManager` scheduling, reboot rescheduling via `BootReceiver`, and 1-tap Tomorrow's Top 3 planning during Bedtime Wind-Down

</details>

<details open>
<summary><b>🧩 Home Screen Widgets & Local Backup (JSON / CSV)</b></summary>

- **Screen Time & Goal Ring Widget**: Today's screen time, circular goal ring, pickups, and Mindful Balance tier
- **Quick Habits & Prayer Widget**: Today's prayer & habit completion counts, Next Prayer countdown, and interactive prayer check-off chips
- **1-Tap Focus Pomodoro Widget**: Current focus phase/countdown, session count, and 1-tap launch straight into `FocusScreen`
- **1-Tap JSON Backup & Restore**: Validated versioned JSON schema via Storage Access Framework (`CreateDocument` / `OpenDocument` — zero storage permissions)
- **CSV Stats Export**: Exports daily screen time, pickups, longest breaks, mood logs, and habit/prayer completion counts as `.csv`

</details>

<img src="docs/assets/sandhour-divider.svg" alt="" width="100%" />

## 🏗️ Architecture & Data Flow

```text
Android UsageStatsManager / UsageEvents / ACTION_USER_PRESENT
         │
         ▼
UsageStatsCalculator & MindfulInsights  ──▶  VacationNoticeService (Breaks, Limits, Overlays, Bedtime)
         │                                              │
         ▼                                              ▼
  SandHourViewModel (StateFlow, IO)     ◀──▶   DataStore Preferences + CustomHabitStore
         │                                              │
         ├──▶ Jetpack Compose UI (5 Tabs)               ├──▶ Jetpack Glance Widgets + WorkManager
         └──▶ PrayerTimesCalculator & MoodManager       └──▶ BackupAndExportManager (SAF JSON / CSV)
```

### Tech Stack

| Layer | Technology |
|---|---|
| **Language & Toolchain** | Kotlin `2.2.10` · JVM `21` · AGP `9.2.1` |
| **UI & Theme** | Jetpack Compose (`BOM 2026.02.01`) · Material 3 Cozy Terracotta & Sand Dark |
| **Home Widgets** | Jetpack Glance (`androidx.glance:glance-appwidget` & `glance-material3` `1.1.1`) |
| **State & Concurrency** | `SandHourViewModel` (`AndroidViewModel` + `StateFlow`) · Kotlin Coroutines |
| **Local Persistence** | Jetpack DataStore Preferences (`1.1.2`) + JSON `CustomHabitStore` |
| **Background & Alarms** | `UsageStatsManager` · `AlarmManager` · `WorkManager` (`2.10.1`) · `WindowManager` |
| **Testing & Release** | JUnit 4 (`64` unit tests) · Android Lint · R8 Minification & Resource Shrinking |

<details>
<summary><b>📂 Project Structure</b></summary>

```text
yourHour/
├── .github/workflows/
│   ├── android-ci.yml                       # Push/PR CI: testDebugUnitTest, lintDebug, assembleDebug
│   └── release.yml                          # Tag v* release APK builder & GitHub Release publisher
├── docs/
│   └── assets/
│       ├── logo.png
│       ├── sandhour-hero.svg                # Animated hourglass hero banner
│       ├── sandhour-showcase.svg            # Animated balance, breath & focus showcase
│       └── sandhour-divider.svg             # Animated section hairline divider
├── fastlane/metadata/android/en-US/         # F-Droid / IzzyOnDroid store listing & changelogs
│   ├── title.txt
│   ├── short_description.txt
│   ├── full_description.txt
│   └── changelogs/
│       ├── 2.txt
│       ├── 3.txt
│       └── 4.txt
├── gradle/
│   ├── libs.versions.toml
│   ├── gradle-daemon-jvm.properties
│   └── wrapper/
├── app/
│   ├── build.gradle.kts                     # versionCode 4, versionName 1.2.0, optional signing, FOSS dependenciesInfo off
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── ic_launcher-playstore.png
│       │   ├── res/                         # Icons, Theme.SandHour, strings, widget XML layouts/providers
│       │   └── java/com/example/yourhour/
│       │       ├── MainActivity.kt          # Entry point, SAF backup/export launchers, 5-tab navigation
│       │       ├── SandHourViewModel.kt     # Hoisted StateFlow state & background orchestration
│       │       ├── UsageStatsCalculator.kt  # Deduplicated usage, timeline events & foreground probe
│       │       ├── MindfulInsights.kt       # 6-tier Mindful Balance, timeline merging & pickup analyzer
│       │       ├── TimeMath.kt              # Pure duration, fractional-hour & goal-percentage math
│       │       ├── PermissionUtils.kt       # Usage access, notifications, overlay check & safe FGS
│       │       ├── AppSettingsManager.kt    # Overlay, prayer location/method & bedtime DataStore
│       │       ├── GoalManager.kt           # Daily screen-time goal (DataStore)
│       │       ├── AppLimitManager.kt       # Per-app daily limits (DataStore)
│       │       ├── ChallengeManager.kt      # Screen-time diet challenges & streaks (DataStore)
│       │       ├── DailyHistoryStore.kt     # Daily usage, pickup & break snapshot history (DataStore)
│       │       ├── PickupTracker.kt         # Real-time ACTION_USER_PRESENT unlock timestamps
│       │       ├── OverlayLogic.kt          # Pure pill accent, clock & pause/pill gating logic
│       │       ├── OverlayController.kt     # Leak-free breathing pause & draggable floating pill
│       │       ├── PrayerTimesCalculator.kt # 100% offline astronomical prayer times & next countdown
│       │       ├── PrayerReminderScheduler.kt & PrayerReminderReceiver.kt
│       │       ├── MoodManager.kt           # 1-line daily mood log & ≥3-day screen-time correlation
│       │       ├── BedtimeLogic.kt          # Bedtime window & wind-down formatting helpers
│       │       ├── HabitManager.kt          # Daily habits, prayers & streak snapshot logic (DataStore)
│       │       ├── CustomHabitStore.kt      # JSON custom habit persistence with legacy migration
│       │       ├── TodoManager.kt           # Task & reminder requestCode persistence (DataStore)
│       │       ├── FocusSnapshotStore.kt    # Saved Pomodoro state shared by the app, alarm & Glance widget
│       │       ├── FocusTimer.kt            # Pomodoro phase rules, alarm-backed timer & FocusAlarmReceiver
│       │       ├── BackupAndExportManager.kt# Versioned JSON backup/restore validation & CSV export
│       │       ├── AlarmHelper.kt           # Exact alarm scheduling with inexact fallback
│       │       ├── ReminderScheduler.kt & ReminderReceiver.kt
│       │       ├── BootReceiver.kt          # Re-arms monitoring & alarms after reboot, update or time zone change
│       │       ├── NotificationHelper.kt    # Channels & deduplicated alert delivery
│       │       ├── VacationNoticeService.kt # Foreground monitor (breaks, goals, limits, overlays, bedtime)
│       │       ├── widgets/                 # Glance widgets: ScreenTimeWidget, HabitsPrayerWidget, FocusWidget
│       │       ├── ui/theme/                # Cozy dark Material 3 palette & typography (SandHourTheme)
│       │       ├── ui/components/           # Shared cards, badges, settings, mood, bedtime & overlay dialogs
│       │       └── ui/screens/              # Home, Stats, Goals, Focus, Life, HabitsContent, Permission
│       ├── test/java/com/example/yourhour/  # JVM unit tests (balance, timeline, prayers, mood, focus, reminders, backup, math)
│       └── androidTest/                     # Instrumented Android tests
├── build.gradle.kts
├── settings.gradle.kts
├── LICENSE
└── README.md
```

</details>

<img src="docs/assets/sandhour-divider.svg" alt="" width="100%" />

## 🔒 Permissions & Privacy

Sand Hour processes all screen-time statistics, unlocks, mood entries, prayer times, habits, and reminders **locally on your device**. The app declares **no `INTERNET` permission** and transmits zero data to external servers.

| Permission | Required? | Purpose |
|---|---|---|
| `PACKAGE_USAGE_STATS` | Required | Reads app foreground durations and `UsageEvents` from Android `UsageStatsManager` (granted manually in **Settings → Special app access → Usage access**) |
| `POST_NOTIFICATIONS` | Optional (Android 13+) | Displays break reminders, goal alerts, per-app warnings, focus completions, Wakt prayer reminders, bedtime wind-down, and task alarms |
| `SYSTEM_ALERT_WINDOW` | Optional (Opt-In) | Renders the calm *"Take a Breath"* Mindful Pause overlay and optional Floating Timer Pill over tracked apps (gracefully falls back to notifications if not granted) |
| `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_SPECIAL_USE` | Required for background monitoring | Keeps `VacationNoticeService` (`screen_time_monitor`) running reliably on Android 14+ |
| `SCHEDULE_EXACT_ALARM` | Optional | Schedules precise to-do and Wakt reminders (graceful inexact fallback when unavailable) |
| `RECEIVE_BOOT_COMPLETED` | Required for persistence | Restores monitoring, pending reminders, prayer Wakt alarms, and widget sync after device reboot |
| Storage Access Framework (`CreateDocument` / `OpenDocument`) | No permission needed | Lets you pick local JSON/CSV export & restore locations directly without broad storage access |

Google cloud backup is turned off (`allowBackup="false"`), so nothing is copied to a Google account. To move to another phone, use **Backup All Data (JSON)** and **Restore Backup** in Settings. Some Android 12+ phones can also copy app data straight from the old phone to the new one during setup.

<img src="docs/assets/sandhour-divider.svg" alt="" width="100%" />

## 📦 Download & Build

### Download Prebuilt APK
There is no account, password, or server to set up. Each phone works only with its own owner's data.

1. On the phone, download `SandHour-v….apk` from the [latest release](https://github.com/raselahmed2023/Sand-Hour/releases/latest) (Android 8.0 or newer).
2. Open the file. If Android asks, allow your browser or file manager to install apps.
3. Open Sand Hour, tap **Grant Usage Access**, and switch Sand Hour on.
   **Android 15 or newer:** if that setting is restricted, go to **Settings → Apps → Sand Hour → More (⋮) → Allow restricted settings**, then try again.
4. On the **Life** tab, tap the line under the prayer times to set your city.

New versions install over the old one and keep your data. If you are using a copy built from source, save a JSON backup and uninstall that copy first, because Android won't replace an app with one signed by a different key.

**Coming from v1.1.1 or older?** Since v1.2.0 the app has a new ID for Google Play, so Android installs it as a separate app. To keep your data:

1. In the old app, open Settings and tap **Backup All Data (JSON)**.
2. In the new app, allow Usage Access, open Settings and tap **Restore Backup (JSON)**.
3. Uninstall the old app, so you don't get every reminder twice.

### F-Droid / IzzyOnDroid Readiness
- **100% FOSS Dependencies:** Uses only Kotlin stdlib, Jetpack Compose, Material 3, DataStore, Jetpack Glance, and WorkManager — zero Google Play Services, Firebase, or crash/analytics SDKs.
- **Reproducible Packaging:** `dependenciesInfo` is disabled (`includeInApk = false`, `includeInBundle = false`) in `app/build.gradle.kts`.
- **Fastlane Metadata:** Standard listing and versioned release changelog stored under [`fastlane/metadata/android/en-US/`](fastlane/metadata/android/en-US/).

### Build From Source

**Prerequisites:** **JDK 21** (e.g., Eclipse Temurin 21) and **Android SDK** (`compileSdk 36.1`, `minSdk 26`).

1. Clone the repository and configure your local Android SDK path in `local.properties` (git-ignored):
   ```properties
   sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
   ```
   *(Or on Linux/macOS: `sdk.dir=/Users/<you>/Library/Android/sdk`)*

2. Build & verify locally:
   ```bash
   ./gradlew testDebugUnitTest lintDebug assembleDebug
   ```

3. Build the R8-minified release APK:
   ```bash
   ./gradlew assembleRelease
   ```
   Without the maintainer's signing key this APK is unsigned, and phones refuse to install it. To try your own build on a phone, use `./gradlew installDebug`.

<img src="docs/assets/sandhour-divider.svg" alt="" width="100%" />

## 🗺️ Roadmap & Contributing

- [x] **v1.0.0** — Screen time dashboard, 7-day charts, per-app limits, Pomodoro flip clock, habits & to-do alarms
- [x] **v1.1.0** — Pickups & longest break, daily timeline, 6-tier Mindful Balance, Mindful Challenges, *"Take a Breath"* overlay & Floating Pill, offline Prayer Times, 1-line Mood insights, Bedtime Wind-Down, Glance widgets, SAF JSON/CSV backup & F-Droid metadata
- [x] **v1.1.1** — Signed APK, cloud backup off, prayer city from the phone's time zone, Android 15 install help
- [x] **v1.2.0** — New app ID, ready for Google Play
- [ ] **Future Ideas** — Per-category app grouping, weekly/monthly printable digest, and localized translations (contributions welcome!)

Contributions, bug reports, and translations are welcome:
1. Fork the repository
2. Create a feature branch (`git checkout -b feat/your-feature`)
3. Add or update unit tests for any behavioral changes
4. Run `./gradlew testDebugUnitTest lintDebug assembleDebug` before opening a Pull Request

---

## 📄 License

This project is licensed under the **MIT License** — see [LICENSE](LICENSE) for details.
