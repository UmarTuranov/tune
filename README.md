# Tune

Android app that turns a video link into music and keeps it in your own library.
iOS 26 look with real Liquid Glass, built with Kotlin and Jetpack Compose.

- **Converter** — paste a link or tap *Share → Tune* in YouTube. Saves AAC, MP3 or Opus with the cover.
- **Library** — search, play, shuffle, favorites, rename, delete.
- **Playlists** — create, rename, add songs, smart *Favorites* playlist.
- **Player** — mini player and full-screen player, background playback with media controls.
- **Updates** — the app checks GitHub Releases and installs new versions itself.

## Screenshots

| Library | Player | Playlists |
|:---:|:---:|:---:|
| <img src="docs/screenshots/library.png" width="240"> | <img src="docs/screenshots/player.png" width="240"> | <img src="docs/screenshots/playlists.png" width="240"> |

| Playlist | Song actions | Converter | Update |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/playlist.png" width="180"> | <img src="docs/screenshots/actions.png" width="180"> | <img src="docs/screenshots/converter.png" width="180"> | <img src="docs/screenshots/update.png" width="180"> |

## Stack

Jetpack Compose · [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) (backdrop) ·
[youtubedl-android](https://github.com/JunkFood02/youtubedl-android) (yt-dlp + FFmpeg on device) ·
Media3 · Room · Coil

Glass components in `ui/glass` are adapted from the AndroidLiquidGlass catalog (Apache-2.0).

## Build

```bash
./gradlew :app:assembleDebug
```

Requires Android SDK 36 and JDK 17. Minimum Android 8.0; the glass blur needs Android 12+.

## Release a new version

```bash
scripts/release.sh 1.2.0 "What changed"
```

The script bumps the version, builds signed APKs for arm64-v8a and armeabi-v7a,
tags the commit and publishes a GitHub release. Installed apps offer the update on next launch.
Signing keys live in `~/.gradle/gradle.properties` (`TUNE_STORE_FILE`, `TUNE_STORE_PASSWORD`,
`TUNE_KEY_ALIAS`, `TUNE_KEY_PASSWORD`) and are never committed.

## Note

Downloading from YouTube may violate its Terms of Service. Use for personal purposes only.
