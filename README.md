# Voxa — Voice-Locked Alarm & Discipline Clock

[![VirusTotal Scan](https://img.shields.io/badge/VirusTotal-Scan%20Report-394EFF?style=for-the-badge&logo=virustotal&logoColor=white)](PASTE_YOUR_VIRUSTOTAL_REPORT_URL_HERE)
[![License: MIT](https://img.shields.io/badge/License-MIT-C8E61E?style=for-the-badge)](LICENSE)

Voxa is a 100% offline Android alarm clock and wake-up discipline app built in Kotlin. Instead of letting you blindly dismiss alarms in your sleep, Voxa requires you to speak a saved wake-up phrase (with fuzzy speech matching) to turn the alarm off.

## Features

* **Voice-Locked Alarms:** Record a rotating pool of wake-up phrases and dismiss alarms by speaking them aloud. Includes a Quiet Emergency Override (typed challenge) when you cannot speak.
* **1-Tap Power Nap:** Quick 20m, 45m, and 90m voice-locked nap alarms.
* **Smart Alarm Controls:** Configurable Ring Duration, Gradual Alarm Volume ramping, Button vs. Gesture snooze modes, Micro-Snooze (max 3), and 12h/24h time format.
* **Soothe (Sleep & Focus Audio):** 105+ offline synthesized soundscapes and melodies (Lo-Fi Chords, Kalimba, Rain & Thunder, Ocean Surf, Campfire, Tibetan Bowls, Bamboo Flute, Alpha Focus) with an interactive player, SeekBar, sleep timer, custom playlists, and local MP3 import.
* **Stopwatch & Timer:** Custom analog-style dials, lap splits (fastest/slowest badges), and reusable timer presets.
* **Wake-Up Discipline Stats:** Tracks 7-day grades (S–F), clean streaks, average dismiss speed, snooze counts, and sarcastic/friendly check-in notifications.
* **Customizable Theme:** Matte Charcoal Dark mode, Warm Light mode, Auto system theme, and a custom RGB UI accent color picker.

## Security & Verification

* **VirusTotal Scan Report (v1.1):** [View full VirusTotal report](https://www.virustotal.com/gui/file/ee3cdd11208f3e12d08c2913ddd9ae67a12cbde2e6e72d019143803bfd3e9650?nocache=1)
* **Note on Sideloaded APK Warnings:** Because Voxa is distributed directly via GitHub Releases with a self-signed certificate (not Google Play) and uses alarm/microphone permissions (`RECORD_AUDIO`, `USE_FULL_SCREEN_INTENT`, `USE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`), some OEM security scanners may occasionally flag it as an unknown app. The entire codebase is open source—you can inspect every file in this repository or compile the APK yourself directly from source.

## Privacy

Voxa runs completely offline on-device with zero ads, zero accounts, and zero cloud tracking. Microphone access is used strictly while holding the speak button to verify your wake-up phrase.

## Building from Source

1. Clone the repository and open it in **Android Studio**.
2. Sync Gradle and run on an Android device (API 26+).
3. To generate a release APK, use **Build → Generate Signed App Bundle / APK** with your own `.jks` keystore.

## License

MIT License