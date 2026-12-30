# PakCall AI

Clean-room Native Android AI Call Screening Assistant (Kotlin + Jetpack Compose + Material 3).
Built completely in the cloud via **GitHub Actions** (zero local SDK/Gradle storage needed).

## Build APK (Free Cloud Build)

1. Create a new GitHub repository (e.g. `pak-call-ai`).
2. Push this folder:
   ```bash
   git init
   git add .
   git commit -m "Phase 1: PakCall AI scaffold & call screening"
   git branch -M main
   git remote add origin https://github.com/<your-username>/pak-call-ai.git
   git push -u origin main
   ```
3. Open your repo on GitHub → **Actions** tab → open the latest **Build PakCall AI APK** run.
4. Download **`PakCallAI-debug-apk`**, extract `app-debug.apk`, and install on your phone.
