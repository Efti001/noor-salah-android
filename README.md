<div align="center">

# 🌙 Noor Salah

**A minimal, offline-first Android app for daily Salah tracking, location-based Adhan alerts, Qibla direction, consistency analytics, and cross-device Google sync.**

![Build Android APK](https://github.com/Efti001/noor-salah-android/actions/workflows/build-apk.yml/badge.svg)
![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026%2B)-0F5132?style=flat-square&logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Kotlin-2.0-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-success?style=flat-square)

</div>

---

## ✨ Highlights

| Screen | What It Does |
| :--- | :--- |
| **Today** | Live location-based prayer times (GPS, city/ZIP search, or offline presets), next-Adhan countdown, one-tap daily Salah checklist (`On time`, `Late`, `Missed`), per-prayer Adhan toggles, and a rotating **Dua for Today** card. |
| **Qibla** | Great-circle bearing & distance to the Kaaba in Makkah with a live rotating compass dial (`TYPE_ROTATION_VECTOR` + accelerometer/magnetometer fallback) and subtle haptic pulse when aligned within ±5°. |
| **Tracker** | Interactive **Weekly** 7×5 prayer grid, **Monthly** calendar heatmap where tapping any date reveals and edits that day's 5 prayers & exact times, per-prayer consistency bars, and a **Weekly Reflection** digest. |
| **Home Widget** | Resizable 4×2 Android home screen widget showing all 5 daily Salah times, active prayer highlight, a 1-tap **Tick Current Prayer** button, and direct tap-to-log on each prayer tile (automatically synced with SQLite & Google Cloud Sync). |
| **Sync & Migration** | **Sign in with Google** (Credential Manager + Firebase Auth + Cloud Firestore) for real-time cross-device sync and automatic phone migration, plus offline **Export / Import `.json`** backup files. |

---

## 🔔 Smart Notifications
- **Real Adhan Audio & Simple Notification Modes (`AlarmManager` + `AdhanPlayerService`)**: Choose from 5 bundled authentic Adhan recordings (**Makkah**, **Madinah**, **Al-Aqsa**, **Cairo**, **Nasser Al-Qatami**) with live in-app preview and **Stop Adhan** / **Mark Prayed** notification controls—or switch to **Basic Notification** (standard chime) or **Silent Banner**. Automatically reschedules after phone reboots or timezone changes.
- **Weekly Reflection Digest (`WorkManager`)**: Every week, summarizes how many Salah you missed, highlights **what you're doing right**, pinpoints **what to focus on**, and includes **today's Dua**.

---

## 🏗️ Architecture

```mermaid
flowchart LR
    UI["Jetpack Compose UI\n(Today · Qibla · Tracker)"] --> VM["SalahViewModel\n(StateFlow)"]
    VM --> REPO["SalahRepository"]
    VM --> CALC["PrayerTimeCalculator\n& QiblaCalculator"]
    VM --> LOC["LocationHelper\n(GPS + Geocoder)"]
    REPO --> DB["SQLite (noor_salah.db)\n+ SharedPreferences"]
    REPO <--> SYNC["CloudSyncManager\n(Google Auth + Firestore)"]
    REPO --> BACKUP["BackupSerializer\n(Portable .json)"]
    CALC --> ALARM["AdhanScheduler\n(AlarmManager)"]
    REPO --> WORKER["WeeklyReflectionWorker\n(WorkManager)"]
```

- **100% Offline-First**: Prayer times (ISNA, MWL, Umm al-Qura, Egyptian, Karachi + Shafi/Hanafi Asr) and Qibla direction are calculated locally via astronomical & spherical geometry equations—no third-party prayer API required.
- **Conflict-Safe Sync**: Every prayer log stores an `updated_at` timestamp so syncing across phones or importing a backup merges cleanly using last-write-wins.

---

## 📱 Install on Your Android Phone

### Option A — Download APK from GitHub Actions (No Local Build Tools)
1. Open the **Actions** tab in this repository and select the latest **Build Android APK** run.
2. Download the **`noor-salah-debug-apk`** artifact and unzip `app-debug.apk`.
3. Transfer `app-debug.apk` to your Android phone and tap it to install.

### Option B — Build & Run in Android Studio
1. Clone this repository and open it in **Android Studio** (Ladybug / 2024.2 or newer).
2. Connect your Android phone with **USB Debugging** enabled (or start an API 35 emulator).
3. Click **Run (`▶`)**.

---

## ☁️ Optional: Enable Google Sign-In & Cloud Sync

Offline SQLite tracking and `.json` backup migration work immediately out of the box. To activate live **Google Sign-In + Cloud Firestore sync**:

1. Create a free project in the [Firebase Console](https://console.firebase.google.com/).
2. Register an Android app with package name **`com.noorsalah.app`** and add your debug SHA-1 fingerprint (from Android Studio: `Gradle → app → Tasks → android → signingReport`).
3. Download **`google-services.json`** and place it at `app/google-services.json`.
4. In Firebase Console:
   - Enable **Authentication → Sign-in method → Google**.
   - Create a **Firestore Database** and deploy the security rules from [`firestore.rules`](./firestore.rules).
5. Re-sync Gradle in Android Studio and rebuild—the `google-services` plugin activates automatically.

---

## 🧪 Testing

Unit tests in [`EngineUnitTests.kt`](./app/src/test/java/com/noorsalah/app/EngineUnitTests.kt) verify:
- Astronomical Salah time accuracy across cities and timezones
- Great-circle Qibla bearings and distance to Makkah
- Weekly reflection missed-prayer & strength/weakness calculations
- Cross-device last-write-wins merge and `.json` backup round-trip integrity

```bash
gradle testDebugUnitTest
```

---

## 📄 License

Released under the [MIT License](./LICENSE).
