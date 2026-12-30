<div align="center">

# 🛡️ PakCall AI

**Open-Source AI Call Screener, Caller ID & Smart Voice Assistant for Pakistan**  
*Built with Native Kotlin, Jetpack Compose (Material 3) & Free Gemini AI — Zero Bloat, Zero Ads, Privacy-First.*

[![Build APK](https://github.com/digitalai670-debug/pak-call-ai/actions/workflows/android-build.yml/badge.svg)](https://github.com/digitalai670-debug/pak-call-ai/actions)
[![Latest Release](https://img.shields.io/github/v/release/digitalai670-debug/pak-call-ai?color=10B981&label=Download%20APK)](https://github.com/digitalai670-debug/pak-call-ai/releases/latest)
[![Platform](https://img.shields.io/badge/Android-10%2B%20(API%2029–35)-3DDC84?logo=android&logoColor=white)](https://github.com/digitalai670-debug/pak-call-ai)
[![License: MIT](https://img.shields.io/badge/License-MIT-38BDF8.svg)](LICENSE)

[**⬇️ Download Latest APK**](https://github.com/digitalai670-debug/pak-call-ai/releases/latest) • [**✨ Features**](#-features) • [**🚀 Quick Setup**](#-quick-setup) • [**🛠️ Architecture**](#-architecture)

</div>

---

## ✨ Why PakCall AI?

Most AI call-screening apps are locked to India or charge monthly subscriptions. **PakCall AI** is a clean-room, open-source alternative designed specifically for **Pakistan** with native support for **Roman Urdu, Urdu, and English**.

- **100% Free to Use & Build** — Powered by free-tier Gemini API & GitHub Actions cloud builds.
- **No Trackers, No Ads, No UPI Lock-in** — Your API key, call logs, and blocklist stay locally on your phone via Jetpack DataStore.
- **Ultra-Lightweight Native Code** — Pure Kotlin + Jetpack Compose with zero heavy SDK bloat.

---

## 🔥 Features

| Feature | Description |
| --- | --- |
| **Smart Call Screening** | Intercepts incoming SIM calls using Android's official `CallScreeningService` |
| **Live Caller ID Overlay** | Floating dark-mode Caller ID card with **Block / Dismiss** buttons |
| **Post-Call & Missed-Call Card** | Instant overlay after calls end so you can block spam in 1 tap |
| **WhatsApp Call Alerts** | Optional `NotificationListenerService` shows Caller ID popup for incoming WhatsApp calls |
| **AI Voice / Text Commands** | Say or type *"Mama ko call lagao aur bolo aaj nahi aunga"* → resolves contact → 1-tap **Call**, **WhatsApp** (`+92` auto-format), or **SMS** |
| **Gemini AI Call Summaries** | Analyzes call notes into structured **Risk Level (`LOW`/`MEDIUM`/`HIGH`)**, **Summary**, and **Suggested Action** in **Roman Urdu / Urdu / English** |
| **Persistent Blocklist & History** | Saved securely on-device via Jetpack DataStore |

---

## 🚀 Quick Setup

1. **Download & Install** the latest APK from [Releases](https://github.com/digitalai670-debug/pak-call-ai/releases/latest).
2. Open **PakCall AI → Home** and grant:
   - **Call Screening Role** (`Set Default` → PakCall AI)
   - **Overlay Window** (`Allow`)
   - **Phone, Contacts & Notifications** (`Grant`)
   - *(Optional)* **WhatsApp Call Alerts** (`Enable`)
3. *(Optional for AI summaries)* Get a free API key from [Google AI Studio](https://aistudio.google.com/apikey), open **Settings**, pick **Roman Urdu / Urdu / English**, and save your key.

---

## 🛠️ Architecture

```mermaid
flowchart LR
    A["Incoming SIM Call"] --> B["PakCallScreeningService"]
    B --> C["ContactLookup & Blocklist"]
    C --> D["CallOverlayService (Caller ID)"]
    E["Incoming WhatsApp Call"] --> F["WhatsAppNotificationListener"]
    F --> D
    G["Voice / Text Command"] --> H["AiCommandParser (Gemini 2.5 Flash)"]
    H --> I["1-Tap Call / WhatsApp / SMS"]
```

- **UI**: Kotlin 2.0 + Jetpack Compose (Material 3 Dark Emerald Theme)
- **Navigation**: 4-Tab Shell (`Home` • `AI` • `Calls` • `Settings`)
- **Storage**: Jetpack DataStore Preferences
- **AI Engine**: Gemini 2.5 Flash REST API (zero extra SDK dependencies)
- **CI/CD**: Automated GitHub Actions APK builds on every push

---

## ☁️ Build Yourself (Cloud — Zero Local Setup)

Fork this repo and push any change to `main` — GitHub Actions automatically builds `app-debug.apk` in ~2 minutes and uploads it under the **Actions** tab.

---

## 🗺️ Roadmap

- [x] **Phase 1**: Call screening core + GitHub Actions CI
- [x] **Phase 2**: Live Caller ID overlay, Post-call summary card, Contact lookup & DataStore
- [x] **Phase 3**: Free Gemini AI call summaries (`Roman Urdu` / `Urdu` / `English`)
- [x] **Phase 4**: 4-Tab UI, AI Voice/Text commands (`Call` / `WhatsApp` / `SMS`), WhatsApp call alerts
- [x] **Phase 5**: Custom vector app logo, dark emerald system theme, MIT License & viral README
- [ ] **Phase 6**: Signed minimal Release APK (~5–10 MB with R8 shrink)
- [ ] **Phase 7**: Optional LiveKit WebRTC / Cloud SIP autonomous voice agent

---

<div align="center">

If you find this project useful, please consider giving it a **⭐ Star** on GitHub!

</div>
