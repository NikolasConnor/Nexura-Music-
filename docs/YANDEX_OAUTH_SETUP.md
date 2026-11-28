# Yandex OAuth setup (prototype)

The app currently uses an OAuth authorization-code flow with PKCE and requests only `login:info`. This verifies a Yandex ID sign-in; it does **not** grant or guarantee Yandex Music catalogue/playback access.

## Register a test application

1. Open [Yandex OAuth](https://oauth.yandex.ru/) and sign in with the account you use for development.
2. Create an application of type **For user authorization**.
3. Add the Android platform and use the package name `com.nexura.music`.
4. The prototype redirect URI is `com.nexura.music:/oauth2redirect`. Register this exact redirect if the console allows it. If the current Yandex Android registration flow requires the official Yandex ID SDK instead, stop and replace the AppAuth prototype with that SDK rather than weakening redirect validation.
5. Request only the minimum Yandex ID profile permission needed for the prototype.

Yandex's current mobile documentation recommends the Yandex ID SDK for Android. The AppAuth implementation here is a PKCE-based prototype and must be validated against the current Yandex OAuth console before release.

## Configure the app

Add the public client ID to the local, untracked `local.properties` file:

```properties
YANDEX_CLIENT_ID=your_public_client_id
```

Then run:

```bash
./gradlew assembleDebug
```

Do not add a client secret to the Android application. Do not commit access tokens, local.properties, or OAuth credentials. The access token is stored locally encrypted with Android Keystore.

## Music API boundary

Yandex ID authorization is separate from Yandex Music API authorization. The current `login:info` scope only concerns Yandex ID profile information. The Music search adapter calls an undocumented community-observed endpoint and may reject this token. No official, stable public API for third-party full-featured Yandex Music clients has been established in this project.

Do not enable additional scopes unless Yandex explicitly makes them available to this OAuth app and their use is permitted. Do not bypass DRM or extract protected stream URLs/keys.
