# Nexura Music

Native Android client for **Yandex Music**. This is a client UI, not a separate music service: the intended catalog, account and library belong to Yandex Music.

> **Status: initial scaffold.** Authentication, catalog requests and playback are not wired yet. No credentials or unofficial API assumptions are embedded in this repository.

## Stack
- Kotlin + Jetpack Compose
- Material 3
- AndroidX Media3 (planned for playback integration)
- Retrofit / OkHttp (planned for networking)
- DataStore (planned for local settings)

## Requirements
- Android Studio with JDK 17
- Android SDK 36
- Android 8.0+ (minSdk 26)

## Build
Open this repository in Android Studio and sync Gradle, or run:

```bash
./gradlew assembleDebug
```

## Current scope
1. Establish the native Compose application shell.
2. Implement a secure, supported Yandex sign-in flow after validating the available OAuth options.
3. Integrate Yandex Music catalog/library endpoints only where permitted and technically reliable.
4. Add playback using Media3, subject to the service's supported playback/DRM rules and subscription requirements.

## Important integration notes
Yandex Music does not provide a stable, documented public API for third-party full-featured clients. Community interfaces are unofficial and may change or be rate-limited. Before integration, review current Yandex terms and the relevant endpoint/licence conditions. Do not bypass DRM, extract private keys, or commit access tokens. Tokens must never be pasted into issues or chat logs.

## Project structure
- `app/` — Android application
- `gradle/` — Gradle wrapper configuration
