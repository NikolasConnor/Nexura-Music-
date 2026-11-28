# Nexura Music 1.0 — release engineering plan

This branch is the dedicated stabilization and productization line for the first 1.0 release. It is intentionally based on the current native Android client and preserves the existing Yandex account, catalogue and playback integration.

## Product promise

Nexura Music 1.0 is a polished native Android client for a user's own Yandex Music account. It must not imply that Yandex provides a stable public third-party Music API: the community-observed catalogue and stream endpoints are unofficial and may change. The client must use only account-authorized, full-length, unencrypted streams; it must not bypass DRM or turn previews into full tracks.

## Workstreams

### 1. App structure and lifecycle
- Keep the Activity responsible for platform entry points and dependency wiring only.
- Separate Compose screens and reusable components from Activity orchestration.
- Move long-lived UI state and asynchronous work into lifecycle-aware state holders/ViewModels.
- Make playback queue ownership explicit and define behavior across rotation, process recreation and service reconnection.
- Prevent stale search/library/lyrics responses from overwriting newer user actions.

### 2. Playback reliability
- Verify MediaSessionService lifecycle, notification controls, lock-screen metadata, audio focus, noisy-output handling and headset/Bluetooth controls.
- Preserve meaningful player errors until a new playback attempt or explicit dismissal.
- Validate stream metadata URLs and final media hosts before handing them to the player.
- Ensure queue next/previous, end-of-track and failed-track behavior are deterministic.
- Restore artwork through immutable, safely-owned image data only; never pass recycled bitmaps to legacy metadata bridges.

### 3. Catalogue and account
- Keep Yandex ID identity and Yandex Music API credentials separate in storage and UI.
- Validate API response shapes and give actionable messages for expired tokens, missing subscription entitlement, rate limits, offline state and incompatible responses.
- Test search, liked tracks, playlists, like/unlike, lyrics and cache invalidation.
- Keep cached metadata separate from credentials and never cache expiring stream URLs.

### 4. UX and accessibility
- Provide consistent loading, empty, error, retry and offline states on every screen.
- Complete first-run setup and explain the two separate account credentials clearly.
- Review touch targets, text scaling, contrast, keyboard behavior, back navigation and screen-reader labels.
- Remove dead controls and misleading status labels.
- Ensure navigation and mini-player remain predictable on small and large screens.

### 5. Security and compatibility
- Never log tokens, authorization headers, signed stream URLs or personal account payloads.
- Restrict remote URL schemes/hosts and avoid cleartext traffic.
- Verify Android 8+ behavior (minSdk 26), modern Android notification/media-session behavior and target SDK 36 requirements.
- Review backup, exported components, intent filters and dependency updates.
- Document unofficial API and account-entitlement limitations.

### 6. Quality gates
- Unit tests for parsers, URL policy, cache policy, queue transitions and error mapping.
- Instrumented/UI tests for onboarding, search, library, settings and player flows where feasible.
- CI must run lint, unit tests and debug/release builds for the stabilization branch.
- Install on physical Android devices and test with an entitled account, including background playback, screen lock, network loss and process recreation.
- Verify release signing certificate, APK/AAB integrity, version metadata and upgrade path before publishing.

## Milestones

1. **Foundation:** branch isolation, Activity/screen separation, URL and playback error hardening, CI coverage.
2. **State and data:** ViewModels/state holders, request cancellation/race protection, cache and API contract tests.
3. **Playback:** service/session/notification/queue lifecycle, metadata and recovery.
4. **Product UX:** finish all screen states, onboarding, accessibility and navigation.
5. **Release candidate:** full automated suite, physical-device smoke matrix, security review, release notes and signed artifact verification.

## Definition of done

A green CI run is necessary but not sufficient. Version 1.0 is ready only when every core flow works on a real device with a real entitled account, there are no known crash-level defects in the release candidate, all critical failure states are understandable and recoverable, the release signing identity is verified, and limitations are documented.

No merge or public release is implied by work on this branch.
