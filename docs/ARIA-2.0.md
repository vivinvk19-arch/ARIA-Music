# ARIA Music 2.0
Baseline 1.2.0 (versionCode 3). Version 2.0 installs separately as com.vivinkarthik.ariamusic. Keep the previous installation for access to old data. Use a stable signing identity; preserve GPL notices, existing playback, settings, playlists and database migrations. Target versionCode greater than every published build.
## Implementation sequence
1. Audit existing services, screens, Room schemas, Google auth, Drive backup, statistics, theme and update implementations. Extend rather than duplicate.
2. Add assistant screen and structured command router: search, play, pause, next, playlist, mood, sleep. Resolve tracks against existing permitted catalog; never fabricate IDs. Use Gemini through authenticated rate-limited server endpoint; no API key in APK or git. Local commands work without AI. Tamil and English speech via Android SpeechRecognizer, explicit microphone permission, push-to-talk.
3. Add mood filters and playlist previews; save only after user confirmation. Natural language search falls back to ordinary search on network/quota failure.
4. Sleep timer in playback service using monotonic time; fade over final 30 seconds, pause, restore previous player volume on cancellation or next playback. Respect audio focus.
5. Reuse Credential Manager and Drive appDataFolder where possible. Optional login; versioned playlist metadata backup, stable IDs, conflict handling, restore preview and account isolation. No audio uploads. Configure OAuth client and signing fingerprints.
6. Local listening events and aggregate daily/weekly/monthly/yearly stats; exclude paused time and deduplicate events. Wrapped shows top songs, artists, listening minutes and shareable summary; allow clearing history.
7. Extend existing Compose theme with AMOLED black, accent picker and persistent preferences.
8. GitHub release checker with versionCode comparison, HTTPS, package/signature validation and user-confirmed installation. No silent install.
## Release gates
Build and unit tests, migration test from 1.2.0, physical-device playback/background tests, offline and quota fallback, Tamil/English voice, OAuth and two-device restore, timer cancellation, update signature continuity. Preserve existing features and licensing. Only distribute permitted music sources. Free quotas are not guaranteed; disable paid billing by default where possible.

## Stable GitHub update setup
When `UPDATE_MANIFEST_URL` is unset, release builds check the configured repository's latest stable GitHub release. Debug previews do not use this fallback. Explicit custom manifest configuration remains authoritative. Drafts, prereleases and missing or ambiguous metadata are ignored.

For a future verified production release, add one hidden marker to its release notes (example only, not authorization to publish):
```html
<!-- aria-update: {"versionCode":6,"versionName":"2.0.0","assetName":"ARIA.apk"} -->
```
Use the actual incremented Android versionCode and versionName, and upload the matching APK asset to that same GitHub release. Use an ordinary tag such as `v2.0.0`. The APK must retain the original application ID and signing identity; the installer still checks package, expected version and signer continuity and requires user confirmation. Verify installation on a real device before publishing. No release is created by the checker.

## Optional Google sign-in and themes
In Google Auth Platform, configure the consent screen/test users, enable Drive API, and create Android OAuth clients for the exact application ID and SHA-1 signing certificate. Debug uses `com.vivinkarthik.ariamusic.debug`; production uses `com.vivinkarthik.ariamusic`. Debug fingerprints may change across CI runs. Create a Web application OAuth client in the same project; set the public client ID and HTTPS verification URL in the repository Actions variables `ARIA_GOOGLE_WEB_CLIENT_ID` and `ARIA_GOOGLE_LOGIN_BASE_URL` (or local.properties keys `aria.google.web.client.id` and `aria.google.login.base.url`). Set the identical client ID on the deployed backend and install the optional requirements. Never put a client secret, Gemini key, or signing key in repository variables or APK. Use the existing no-cost host only after the owner reviews the deployment; real OAuth sign-in and two-account/two-device backup tests are mandatory before release. Sign-in is optional and the verified profile is process-local; Drive authorization is separate and metadata backup is manual. Legacy unauthenticated email-keyed cloud requests are blocked, including old scheduled uploads; local backup/restore remains available.

Appearance now includes seven additional dark palettes and three light palettes, retaining the original ARIA, AMOLED and Ocean IDs. Selected theme persists using the existing preference. Verify UI contrast and system bars on a physical device.

## Update signature negative checks
CI now flips a byte in the built APK payload and confirms the SDK signature verifier rejects it. It also re-signs a temporary copy with a disposable test key, confirms its package/version are unchanged but certificate differs, then deletes the copies and verifies the original again before artifact upload. Repository policy tests independently reject signer mismatch, unsigned archives, wrong package and version. These checks do not replace the real-device upgrade test from 1.2.0 or production certificate continuity verification; only the original verified debug artifact is uploaded.

## 2.0.0-beta.2 (versionCode 5)
Selective Google Drive restore preview now distinguishes missing and existing playlists, lets the user select individual missing entries or select all, and rechecks account and local playlist IDs immediately before the transactional insert. No existing playlist is overwritten or deleted. Previous snapshots remain compatible. This is a debug preview; actual Google configuration and two-device tests remain required.

## OAuth setup diagnostics and verification limits
Google account settings now show the installed package, build version and public SHA-1/SHA-256 signing fingerprints, with a copy option. Use the SHA-1 from the exact installed build to configure the Android OAuth client; no private signing key or token appears there. The backend now caps challenge issuance to 60 per rolling minute and simultaneous ID-token verifications to four; busy responses do not consume a valid challenge. HTTP integration tests cover nonce replay, unconfigured and malformed requests, rejection of email-only claims and separation from assistant authorization. These process-local limits supplement rather than replace HTTPS proxy throttling. Live sign-in remains gated by owner OAuth and deployment configuration.

## Gemini connection across navigation
A verified private backend connection now remains available while navigating between app screens in the same process. Only the normalized HTTPS endpoint is persisted; the private token is never written to preferences or displayed after successful connection. Editing the endpoint or token disconnects the previous connection, and authorization rejection clears the matching session. Explicit disconnect or process death clears the token. The connection test remains quota-free (no model call). Live Gemini confirmation still needs the owner-configured free-quota backend.

## 1.2.0 database compatibility gate
The versionCode 3 baseline commit (`af47e79b1bf3ae80d9f457ea154c27a33965de28`) and the development branch both export Room schema version 19 with the same identity hash (`f1de4c2b6f867f85b0aee618efbb2213`) and byte-identical schema JSON. CI now checks the baseline schema blob and checks for modified or newly generated schema files after building, before uploading the APK. This protects against accidental incompatible schema changes; a deliberate future migration requires its own compatibility test and revision of this gate. The actual legacy data migration with the original production signing identity and real playlists, history, downloads and settings remains a physical-device release gate.

## Verify update files before presenting Install
The update manager now checks cached APKs and completed downloads for the expected package, version and current signing certificate before offering an Install button. A partial or wrong-signer cached file is treated as a new download candidate instead of a ready update. A completed download that fails verification reports an error. Verification runs off the UI thread; installation still independently copies the APK into private storage and rechecks it before launching the system installer. The on-device test must include a truncated download followed by retry and an appropriately signed upgrade.

## Independent Google-only backend configuration
The private HTTPS backend can now start without Gemini credentials, enabling OAuth staging without making model requests. Leave all three Gemini settings unset; partial Gemini configuration fails startup, and assistant requests return 503 without consuming quota. Google sign-in still requires the configured Web client, verified Google ID token and single-use nonce. Offline HTTP and startup tests cover this mode, but real OAuth setup, deployment and device tests remain owner-controlled.
