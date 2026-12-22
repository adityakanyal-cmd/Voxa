# Voxa

Offline Android alarm clock, stopwatch, timer, and wake-up accountability app written in Kotlin. Alarms stay locked until you speak your saved wake-up phrase, backed by local discipline tracking and an alternating English/Hinglish roast engine.

## Features

- **Voice-Locked Alarms** — Requires speaking your configured wake-up phrase (`SpeechRecognizer`, 72% match threshold) to dismiss a ringing alarm.
- **Power Nap Presets** — One-tap `20m`, `45m`, and `90m` voice-locked nap alarms from the home tab.
- **Limited Micro-Snooze & Override** — Up to 3 snoozes per alarm via volume buttons, tap, or multi-directional drag circle, plus a no-paste typing Emergency Override with a 25-second pause window.
- **Stopwatch & Lap Timing** — Custom `Canvas` sweep dial with centisecond timing, split/total lap history, and `FAST` / `SLOW` lap badges.
- **Timer & Custom Presets** — Countdown dial with `+1:00` extend, custom sound selection (system tones, chime, vibrate-only, or MP3/WAV audio file), and vertical preset cards saved locally (tap to load, long-press to start immediately).
- **Discipline Stats** — Tracks clean wake-up streaks, 7-day color-coded history, average and fastest dismiss speed, snooze counts, Voice vs. Override split, "Still in Bed" relapses, and a rolling 7-day grade (`S` to `F`).
- **Alternating Roast Engine** — 150 lines (100 English + 50 Hinglish) across morning wake-ups, 15-minute check-ins (`I'm Up` / `Still in Bed`), daytime reality checks, and an 11 PM bedtime nudge. Uses separate shuffle bags per category and language to cycle 1 English → 1 Hinglish without immediate repeats. Adjustable levels: `BRUTAL`, `SARCASTIC`, `FRIENDLY`, and `OFF`.

## Screenshots

| Alarm | Stopwatch | Timer | Stats |
| :---: | :---: | :---: | :---: |
| ![Alarm](screenshots/alarm.jpeg) | ![Stopwatch](screenshots/stopwatch.jpeg) | ![Timer](screenshots/timer.jpeg) | ![Stats](screenshots/stats.jpeg) |

## Download & Install

Grab **`Voxa-v1.0.apk`** from the **Releases** section on the right side of this repository.

1. Download the APK on your Android device and tap it to install (allow *Install unknown apps* if prompted).
2. Open Voxa, record at least one wake-up phrase in **Settings**, and grant **Microphone**, **Notifications**, **Full-Screen Alarm**, and **Display Over Apps** permissions so alarms can launch reliably over the lock screen.

### Note on Security Warnings

Because Voxa is a sideloaded indie APK (not distributed through the Play Store) and requests microphone, full-screen intent, and overlay permissions for alarm dismissal, Google Play Protect or built-in device scanners (such as Realme/Oppo Phone Manager) may flag it as unrecognized or risky. After verifying that the file came from this repository's official Releases page, tap **More details → Install anyway** or **Ignore** to proceed. All alarms, presets, roast history, and stats stay local on your device—no account, analytics, or backend server is used—and the full source code is available right here to inspect.
[![VirusTotal Scan](https://img.shields.io/badge/VirusTotal-View%20Scan%20Report-394EFF?style=flat&logo=virustotal&logoColor=white)](https://www.virustotal.com/gui/file/85140df533e8e0b18b1102319b4b0b5af8a8fd877dee99d1d4718ebc5e1ba2b6?nocache=1)

## Tech Stack

- **Language:** Kotlin
- **UI:** Android XML layouts (dark emerald palette: `#070C0B`, `#15574A`, `#2E9E7E`) and custom `Canvas` views
- **Android APIs:** `AlarmManager` (exact wake-ups), foreground `Service`, `SpeechRecognizer` (`en-IN`), `NotificationCompat` (`BigTextStyle`), `RingtoneManager` & Storage Access Framework (`OpenDocument`)
- **Persistence:** Offline `SharedPreferences` with JSON serialization (`org.json`)

## Project Structure

- `MainActivity.kt` — 4-tab dashboard host (Alarm, Power Nap, Stopwatch, Timer, Discipline Stats)
- `AlarmRingActivity.kt` — Lock-screen voice verification, snooze controls, and Emergency Override
- `AlarmHelper.kt` & `AlarmService.kt` — Alarm scheduling, phrase matching, and foreground ringing service
- `AlarmEditorActivity.kt` — Alarm creation and editing
- `TimerHelper.kt`, `TimerService.kt`, `TimerReceiver.kt` — Countdown state, presets, and audio alerts
- `StopwatchDialView.kt`, `TimerDialView.kt`, `SlideToSnoozeView.kt` — Custom `Canvas` UI components
- `StatsHelper.kt` — Offline wake-up logging, streaks, and 7-day grading
- `RoastLibrary.kt`, `RoastHelper.kt`, `RoastReceiver.kt` — 150-roast alternating shuffle-bag engine and scheduled check-ins
- `SettingsActivity.kt` — Wake-up phrase management, snooze mode, and roast intensity

## Build From Source

1. Clone this repository and open the folder in **Android Studio**.
2. Wait for **Gradle Sync** to finish.
3. Connect a physical Android device (microphone recognition and lock-screen alarm behavior are best tested on real hardware) and click **Run**.

**Package ID:** `com.aditya.Voxa`
