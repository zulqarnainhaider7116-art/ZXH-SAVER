# ZXH SAVER

Original Android client in the `zxh-saver-android` branch, using the ZXH MovieBox Stream API deployment at `https://zxh-moviebox-api.vercel.app`.

## App identity
- Display name: ZXH SAVER
- Application ID: `com.zxh.official.saver`
- Minimum Android: 7.0 (API 24)
- UI: original light clay / soft-glass inspired interface
- Stack: Java, AndroidX, Material Components and Media3

## Implemented features
- Home discovery, Movies, TV Series and Animation catalogues
- Search and title detail lookup
- Stream metadata resolution and Media3 playback
- Available subtitle tracks
- Android DownloadManager download through the API proxy
- Local saved library

## Build
Open in Android Studio or run `gradle assembleDebug`. GitHub Actions builds a debug APK on pushes to this branch and uploads it as an artifact.

## API routes
`/health`, `/home/all`, `/movies`, `/tv-series`, `/animation`, `/search`, `/detail/{slug}`, `/api/stream/{subject_id}`, `/api/stream/{subject_id}/captions`, `/api/stream/{subject_id}/subtitles/{lang}`, and `/api/stream/{subject_id}/proxy`.

The API backend is a separate project. No upstream service credentials or private tokens are bundled in this app. Playback and download availability depends on the upstream provider and the API service. Use the service only for content you are authorized to access.

The backend project documents its upstream Moviebox-API dependency as MIT-licensed; see that repository's LICENSE. ZXH SAVER is an independent client, not affiliated with MovieBox or ZoraSave.


## Android build

GitHub Actions builds the debug APK on pushes to `zxh-saver-android`. The artifact is named `ZXH-SAVER-debug` and contains `app-debug.apk` after a successful run.
