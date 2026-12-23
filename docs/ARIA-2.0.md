# ARIA Music 2.0
Baseline 1.2.0 (versionCode 3). Keep application ID and original signing identity; preserve GPL notices, existing playback, settings, playlists and database migrations. Target versionCode greater than every published build.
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
