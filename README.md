# Nexura Music

Native Android music client interface for a user's own Yandex Music account. Nexura provides its own Compose interface; the catalog, account, library and eligible audio streams remain provided by Yandex Music.

> **Current status: pre-release development (0.3.0).** Core account separation, catalog search, liked tracks, playlists, artwork and Media3 playback wiring are implemented in the feature branch. This is not yet a verified release: unit tests and the current APK build must pass, then the app must be tested with a real account on an Android device.

## Features implemented

- Native Kotlin + Jetpack Compose + Material 3 interface.
- Separate Yandex ID and Yandex Music credentials.
- Local credential encryption using Android Keystore AES/GCM and DataStore.
- Catalog search with page navigation.
- Liked tracks: resolve short like references to full track metadata in batches.
- User playlist list and playlist contents.
- Add/remove a track from likes.
- High-resolution track and album artwork with Coil memory/disk caching.
- Persistent local cache for liked tracks, playlists and playlist contents, including offline fallback and explicit refresh.
- Track lyrics with LRC timestamp parsing, active-line highlighting and local lyrics cache where the endpoint provides them.
- Media3 ExoPlayer + MediaSessionService for background playback.
- Queue navigation, automatic next-track handling, pause/resume, seeking and progress.
- Playback resolution is restricted to full-length, unencrypted MP3 variants returned for the signed-in account. Preview-only variants and protected transports are not used.

## Stack

- Kotlin, Jetpack Compose, Material 3
- Yandex LoginSDK 3.1.3 for Yandex ID identity
- Retrofit / OkHttp / Gson
- Android Keystore AES/GCM + DataStore
- Media3 ExoPlayer, MediaSessionService
- Coil for artwork loading

## Build and tests

Use JDK 17 and Android SDK 36:

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

GitHub Actions runs unit tests before building the debug APK. It supports manual execution through **Actions → Android build → Run workflow** and uploads the `nexura-music-debug` artifact after a successful build.

A public Yandex OAuth client ID can be supplied in the untracked `local.properties` file:

```properties
YANDEX_CLIENT_ID=your_public_yandex_oauth_client_id
```

The client ID is public configuration. Never commit a client secret or access token. The app does not need the Yandex OAuth client secret in its APK. The separate Yandex Music token is entered by the user in Settings and encrypted locally.

## API and authorization limitations

Yandex ID login is separate from Yandex Music access. A successful Yandex ID profile check does not prove that the account has Music API access.

The Yandex Music catalog and stream endpoints used by this project are community-documented and unofficial; they are not a stable public third-party Music API and may change or stop working without notice. Full playback depends on the account being entitled to a full-length MP3 variant (normally an active Yandex Plus subscription) and the service returning that variant.

Nexura does not bypass DRM, decrypt protected streams, use preview-only variants as full tracks, scrape passwords, or log credentials. The app is a personal-use experiment and is not affiliated with or endorsed by Yandex. Review applicable Yandex terms before distributing builds.

## Remaining release work

1. Run the current unit tests and Android build on the latest feature branch.
2. Install the resulting APK and test account status, search, likes, playlists and stream playback on a real device.
3. Fix any live API response differences discovered during device testing.
4. Add richer album and artist pages, playlist editing, lyrics and offline features only where access and terms permit.
5. Produce and verify a signed release APK/AAB and document installation/update steps.
