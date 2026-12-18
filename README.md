# Kiyara — Hindi & English AI Voice Assistant (Android APK)

**Kiyara** ek custom Iron Man HUD style Android Voice Assistant app hai jo **हिन्दी (hi-IN)**, **Hinglish (en-IN)**, aur **English (en-US)** dono samajhti aur bolti hai.

## ✨ Features
- **हिंदी & English Voice Assistant**: `SpeechRecognizer` + `TextToSpeech` (Settings me `hi-IN`, `en-IN`, ya `en-US` chunein).
- **AI Chat & सामान्य बातचीत**: Bring-your-own API key support — **Gemini**, **OpenAI**, **OpenRouter**, **Custom OpenAI-compatible URL (Ollama/Local)**, ya **Offline mode**.
- **Mobile Apps & Permitted Settings Control**:
  - Installed apps kholna (`YouTube खोलो`, `Open WhatsApp`, `Chrome kholo`)
  - Permitted Android Settings open karna (`WiFi settings`, `Bluetooth settings`, `Brightness/Display settings`, `Sound`, `Battery`, `Hotspot`, `Location`, `Airplane mode`, `App permissions`)
- **Camera & Screen Access (अनुमति के साथ)**:
  - Camera kholne se pehle runtime `CAMERA` permission maangi jati hai.
  - Screen Access ke liye Android ka official `MediaProjection` consent dialog dikhta hai (user allow kare tabhi).
- **Reminders, Alarms & Timers**: Local notifications + Android Alarm/Timer Intents (`10 minute baad reminder lagao`, `7:30 baje alarm lagao`, `5 मिनट का टाइमर`).
- **Memory & Notes Archive**: On-device notes, long-term memories, aur active reminders manage karein (AI chat context me automatically judte hain).
- **Custom Kiyara HUD UI**: Animated cyan `ArcReactorView` (Standby / Listening / Thinking / Speaking states), Home Screen Quick Widget, aur Draggable Floating Bubble overlay.

## 🛠️ APK Build Kaise Karein (GitHub Actions — Bina Android Studio)
1. Is folder (`kiyara-android`) ko ek naye GitHub repository me push karein:
   ```bash
   cd kiyara-android
   git init
   git add .
   git commit -m "Initial Kiyara AI Voice Assistant"
   git branch -M main
   git remote add origin https://github.com/<USERNAME>/<REPO>.git
   git push -u origin main
   ```
2. GitHub repo ke **Actions** tab me jayein — **Build Kiyara APK** workflow automatically chalega (~2–3 minutes).
3. Build complete hone par **Artifacts** section se **`Kiyara-AI-APK`** download karein, unzip karein, aur `app-debug.apk` apne phone me install karein.

## 🔑 AI Chat Setup
App open karke top-right **Settings (gear icon)** dabaye:
- Provider chunein: **Gemini** (default `gemini-2.0-flash`), **OpenAI**, **OpenRouter**, **Custom URL**, ya **Offline**.
- Apni API key paste karein aur **SAVE CONFIGURATION** dabaye.
- API key sirf aapke phone ke private app storage (`allowBackup="false"`) me save hoti hai.
