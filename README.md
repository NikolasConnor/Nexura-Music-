# Nexura Music

Native Android client interface for **Yandex Music**. Nexura Music is not a separate streaming service: the intended account, catalog and library are Yandex Music.

> **Current status: early development (0.1.0).** The native UI, Yandex LoginSDK integration, encrypted token storage, catalog search adapter and Media3 session service are in the repository. The Android debug APK builds successfully in GitHub Actions. A live sign-in on a physical device and Yandex Music account integration still require device-side verification.

## Stack
- Kotlin + Jetpack Compose + Material 3
- Liquid Glass-inspired dark interface
- Official Yandex LoginSDK 3.1.3 for native Android sign-in
- Android Keystore AES/GCM + DataStore for token storage
- Retrofit / OkHttp (no credential logging)
- Media3 ExoPlayer + MediaSessionService

## Build
Open the project in Android Studio with JDK 17 and Android SDK 36, then sync Gradle.

A local Yandex OAuth client ID can be supplied in the untracked `local.properties` file:

```properties
YANDEX_CLIENT_ID=your_public_yandex_oauth_client_id
```

The client ID is public configuration, not a secret. Never commit a client secret or access token. The app does not need or accept a client secret in its APK.

For command-line builds, use the checked-in Gradle wrapper:

```bash
./gradlew assembleDebug
```

GitHub Actions also builds a debug APK on pushes to `main` and publishes it as the `nexura-music-debug` artifact when the build succeeds.

## Current implementation
- Native Compose shell with Home, Search, Library and Settings tabs.
- Liquid Glass-style panels, gradients and floating navigation.
- Native Yandex ID authorization using the official Yandex LoginSDK 3.1.3.
- OAuth token encrypted with an AES/GCM key held by Android Keystore.
- Search adapter for the community-observed `GET https://api.music.yandex.net/search` endpoint.
- Media3 playback session service foundation.

## API and authorization limitations
Yandex OAuth is an official service. Registering an OAuth application and using PKCE are documented by Yandex. This project requests only the minimal `login:info` Yandex ID scope by default; that scope does **not** promise access to Yandex Music catalogue or playback.

Yandex Music does not offer a stable, documented public API for third-party full-featured clients. The music endpoint adapter is based on community-observed behaviour and can stop working, require additional access, or be rate-limited. Before enabling more scopes or distributing builds, confirm that the relevant access is available to the registered OAuth application and permitted by the applicable Yandex terms.

No DRM bypass, private-key extraction, password scraping, or token logging is implemented. Full playback may require an eligible Yandex Music subscription and a service-authorized stream URL.

## Next milestones
1. Install the latest debug APK and verify Yandex ID sign-in on a physical Android device.
2. Validate the returned OAuth token and user profile without exposing credentials.
3. Verify search against a test account and confirm the permissions available for the music API.
4. Implement library endpoints and typed response models.
5. Connect authorized stream resolution to Media3 and add player controls.
6. Add instrumentation tests and a signed release build.
