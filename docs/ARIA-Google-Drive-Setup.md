# Google Drive playlist backup preview

ARIA uses Google Play services AuthorizationClient, the Drive appDataFolder scope and a Google-issued access token to identify the currently authorized Drive account. No passwords, client secrets, Gemini keys, or access/refresh tokens belong in this repository. This is user-initiated backup and restore, not automatic multi-device synchronization or app-wide Google login.

## Developer setup
1. In a Google Cloud project you control, enable the Google Drive API and configure Google Auth Platform consent. For a private test register your Google account as a test user.
2. Register an Android OAuth client with the actual package ID and SHA-1 signing certificate fingerprint. Release package: com.vivinkarthik.ariamusic; debug package: com.vivinkarthik.ariamusic.debug. Use the **actual** signing certificate for each APK. CI-generated debug keys can vary; use a stable private test key for repeated device tests. Do not share the private signing key.
3. Request only the drive.appdata scope. Do not add client secrets to Android code. Docs: https://developers.google.com/identity/protocols/oauth2/resources/loopback-migration and https://developers.google.com/workspace/drive/api/guides/appdata.
4. On the device, open Settings > Google Drive. Authorize the Google account and confirm the displayed account before backup.
5. On a second device using the same app and OAuth project, authorize the same Google account, open Browse backups, preview a recent snapshot, restore missing playlists. Switch to a second account and verify that its Drive folder does not show the first account's backup.
6. Confirm permission cancellation, network errors and account mismatch fail safely. Existing playlists must remain unchanged on restore; this preview does not synchronize edits to existing playlists, delete remote backups, back up special playlists/favourites, local files, streamed audio, history, passwords or settings. Local library remains device-wide, not an account-specific database. Only supported online catalog IDs in editable locally created playlists are backed up.

A signed release and physical-device OAuth verification are required before this is declared working. No paid services are required by this implementation; Google's quotas and policies still apply.

## Backup history
Each successful backup creates a separate metadata snapshot. Browse backups shows up to 20 recent snapshots for the authorized account; earlier files are retained but not currently displayed. Preview and restore require the same Google-issued account ID. The app rechecks authorization immediately before local restore, skips existing playlist IDs, and never deletes or overwrites existing playlists. This is manual, non-destructive restore, not automatic synchronization.

## Consent before upload
The backup dialog starts with no playlists selected. Select the individual playlists you own and want to upload, or explicitly select all. The dialog shows the authorized Google account, supported track counts and an overall count of excluded track entries. A partial selection creates a partial snapshot; it does not alter the local library or previous snapshots. The device database is still shared locally, so this is not app-wide account isolation.
