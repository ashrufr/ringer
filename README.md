# ringer

Android app that **simulates an incoming call after a countdown**, playing a
chosen MP3 ringtone with a full-screen call UI (works on the lock screen).

## Features

- Pick an MP3 ringtone and a background image from storage
- Set a caller name and countdown (seconds) before the "call" starts
- Foreground service with countdown notification and vibration ticks
- On timeout, plays the MP3 in a loop at adjustable volume and launches a
  full-screen call screen (shows over the lock screen)
- Accept/reject buttons stop the ringing
- Overlay (draw-over-apps) and notification permissions handled in-app
- Wake lock keeps the device awake during the countdown/ring

## Requirements

- Android Studio / Gradle
- Android SDK: compileSdk 34, minSdk 26, targetSdk 34
- Java 8

## Build

```sh
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

## Permissions

- `SYSTEM_ALERT_WINDOW` (overlay), `FOREGROUND_SERVICE` /
  `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `READ_MEDIA_AUDIO` /
  `READ_EXTERNAL_STORAGE`, `POST_NOTIFICATIONS`, `VIBRATE`, `WAKE_LOCK`

## Project

Source: <https://github.com/ashrufr/ringer>
