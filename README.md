# Swarg Social — Official Native Kotlin Android App (`online.hiamar.swargsocial`)

100% Pure Official Google Android SDK + Kotlin app for [Swarg Social](https://swargsocial.hiamar.online/).

## Features
- Native Full-Screen Incoming Call Screen + Looping Ringtone (`IncomingCallActivity` + `CallRingtoneService`)
- Firebase Cloud Messaging (FCM) background & lock-screen wakeup (auto-activates when `app/google-services.json` is added)
- Telegram-style In-App Self-Updater via GitHub Releases (`AppUpdater.kt`)
- Full WebRTC Audio/Video, Voice Note, Photo, PDF & File upload/download support
- Zero-laptop cloud APK builds via GitHub Actions (`.github/workflows/build-apk.yml`)
