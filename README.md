# Voxa — Voice-Locked Alarm & Discipline Clock

[![VirusTotal Scan](https://img.shields.io/badge/VirusTotal-Scan%20Report-394EFF?style=for-the-badge&logo=virustotal&logoColor=white)](https://www.virustotal.com/gui/file/ee3cdd11208f3e12d08c2913ddd9ae67a12cbde2e6e72d019143803bfd3e9650)
[![License: MIT](https://img.shields.io/badge/License-MIT-C8E61E?style=for-the-badge)](LICENSE)

Voxa is a 100% offline Android alarm clock, sleep soundscape player, and wake-up discipline app built in Kotlin. Instead of letting you blindly dismiss alarms in your sleep, Voxa requires you to speak a saved wake-up phrase (with fuzzy speech matching) to turn the alarm off.

## Screenshots

| Alarm Dashboard | Soothe (New) | Settings & Themes |
| :---: | :---: | :---: |
| <img src="screenshots/alarm.png" width="220" alt="Alarm Tab" /> | <img src="screenshots/soothe.png" width="220" alt="Soothe Tab" /> | <img src="screenshots/settings.png" width="220" alt="Settings" /> |

| Stopwatch | Timer | Discipline Stats |
| :---: | :---: | :---: |
| <img src="screenshots/stopwatch.png" width="220" alt="Stopwatch Tab" /> | <img src="screenshots/timer.png" width="220" alt="Timer Tab" /> | <img src="screenshots/stats.png" width="220" alt="Discipline Stats Tab" /> |

## Features

* **Voice-Locked Alarms:** Record a rotating pool of wake-up phrases and dismiss alarms by speaking them aloud. Includes a Quiet Emergency Override (typed challenge) when you cannot speak.
* **Smart Alarm Controls:** Configurable Ring Duration, Gradual Alarm Volume ramping, visual Button vs. Gesture snooze modes, Micro-Snooze (max 3), and 12h/24h time format.
* **Soothe — Offline Sleep & Focus Audio:**
    * **105+ Built-In Offline Tracks** synthesized in real time across 5 playlists (*Lo-Fi & Melodies*, *Rain & Nature*, *Deep Sleep*, *Inner Calm*, and *Study & Focus*) with zero APK bloat.
    * **Interactive Music Player:** Full Now Playing sheet with draggable SeekBar, live timestamps, `-10s` / `+10s` seek, Previous / Next track, Play / Pause, Loop toggle, and an auto-stop **Sleep Timer**.
    * **Custom Playlists & Local Audio:** Create your own playlists, import `.mp3` / `.wav` songs directly from phone storage, or jump into curated YouTube calm mixes.
* **Stopwatch & Timer:** Custom analog-style dials, lap splits (fastest/slowest badges), and reusable timer presets.
* **Wake-Up Discipline Stats:** Tracks 7-day grades (S–F), clean streaks, average dismiss speed, snooze counts, and customizable check-in notifications.
* **Customizable Theme:** Matte Charcoal Dark mode, Warm Light mode, Auto system theme, and a custom RGB UI accent color picker.

## Security & Verification

* **VirusTotal Scan Report (v1.1):** [View full VirusTotal report](https://www.virustotal.com/gui/file/ee3cdd11208f3e12d08c2913ddd9ae67a12cbde2e6e72d019143803bfd3e9650)
* **Note on Sideloaded APK Warnings:** Because Voxa is distributed directly via GitHub Releases with a self-signed certificate (not Google Play) and uses alarm/microphone permissions (`RECORD_AUDIO`, `USE_FULL_SCREEN_INTENT`, `USE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`), some OEM security scanners may occasionally flag it as an unknown app. The entire codebase is open source—you can inspect every file in this repository or compile the APK yourself directly from source.

## Privacy

Voxa runs completely offline on-device with zero ads, zero accounts, and zero cloud tracking. Microphone access is used strictly while holding the speak button to verify your wake-up phrase.

## Building from Source

1. Clone the repository and open it in **Android Studio**.
2. Sync Gradle and run on an Android device (API 26+).
3. To generate a release APK, use **Build → Generate Signed App Bundle / APK** with your own `.jks` keystore.

## License

MIT License