<div align="center">

<img src="app/src/main/res/drawable-nodpi/launcher_logo.png" width="120" alt="Musickle logo">

# 🎧 Musickle – Your Music. Your Rules.

**A modern Android music player for playing and organizing your local music files.**

![Platform](https://img.shields.io/badge/platform-Android%207.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
![Language](https://img.shields.io/badge/language-Java%2017-orange?style=flat-square&logo=openjdk&logoColor=white)
![Player](https://img.shields.io/badge/player-Media3%20ExoPlayer-8B6CFF?style=flat-square)
![Languages](https://img.shields.io/badge/languages-English%20%7C%20German-8B6CFF?style=flat-square)

</div>

---

## About

Tired of ads, subscriptions, and unnecessary accounts just to listen to music you already own?

**Musickle is a simple, privacy-focused music player that puts you in control of your music.**

It plays audio files stored directly on your device – no streaming services, no accounts, no ads, and no internet connection required.

Musickle automatically scans your local music library and lets you organize your collection with custom playlists. Enjoy background playback, an immersive full-screen audio visualizer, and a personalized home screen with quick access to your library, currently playing tracks, and listening statistics.

Want to keep your music in sync across multiple devices? Musickle also offers optional cloud synchronization through folders such as Google Drive.

**Your music should be yours. Musickle makes it that simple.**

The interface is available in **English and German**. English is the default; choose a language in **Settings**. Your choice is saved on the device.

## Features

### 🎧 Library & playback
- Home screen with a purple night-sky design, a pinned header with sync and
  settings shortcuts, featured artwork, recently played song and shortcuts to
  songs and playlists
- The currently playing song is shown on the home screen with a live playback
  progress bar
- Library with separate **All** and **Playlists** tabs; albums and artists are
  not separate library sections
- Search by title, artist or file name, opened from the library search icon
- Song cards show embedded cover artwork when available
- Background playback with notification and lock-screen controls (Media3 `MediaSession`)
- Pauses automatically when headphones are unplugged
- Home artwork player shows the current title and artist, with play/pause controls
- Tapping a song starts playback without opening the visualizer by default.
  Tap the currently playing song again to open it. Enable **Open the visualizer
  when starting a song** in Settings to restore the one-tap behavior
- Library and statistics screens include the full mini player with **shuffle**
  and **repeat** (off / all / one); your choice is remembered

### 📊 Listening statistics
- Statistics screen accessible from the bottom navigation and from the home screen
- Listening-time graph with week, month and year views
- Tracks listening time, song plays and top artists locally while music plays
- Statistics start collecting after this feature is installed; earlier listening
  history is not available

### 📋 Playlists
- Create, rename and delete playlists
- Add songs from the library via the "⋮" menu
- Reorder songs with drag & drop, remove them with one tap
- Playback continues through the playlist

### 🌊 Now Playing visualizer
- Full-screen player with a visualizer design that runs fully offline
- Title, artist, album and **cover art are read directly from the audio file's tags**
  (songs without a cover get a generated placeholder)
- The spectrum reacts to the real audio output using Android's `Visualizer` API
  (needs the microphone permission, see [Permissions](#permissions)).
- Screen stays on while the player is open

### ☁️ Cloud sync (optional)
- Sync songs and playlists with a folder on any storage provider that Android's
  file picker offers (e.g. Google Drive)
- Supported formats: `mp3`, `m4a`, `aac`, `flac`, `ogg`, `opus`, `wav`
- Playlists are stored in `playlists.json` with per-device state snapshots;
  content-based song IDs distinguish duplicate file names, and deletion markers
  propagate playlist and track removals across devices
- Optional automatic sync when an internet connection becomes available
  (at most every 5 minutes)
- Newly synced songs are highlighted with a **NEW** badge for one day
- Musickle itself never connects to the internet or sees your login. The
  storage app (e.g. Google Drive) does the transfer

### ⚙️ Settings
- Choose English or German; English is selected by default and the choice is
  saved between app launches
- Choose whether starting a song immediately opens the visualizer or requires
  tapping the currently playing song again

## Privacy

- ✅ **No `INTERNET` permission**, the app cannot access the network itself
- ✅ The visualizer's web view blocks all network loads and runs from local assets
- ✅ Your music stays on your device (or in the cloud folder you choose yourself)
- ✅ The microphone permission is only used for Android's audio analysis.
  **Musickle does not record anything**

## Permissions

| Permission | Why |
|---|---|
| `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE` (Android ≤ 12) | Find and play your music |
| `WRITE_EXTERNAL_STORAGE` (Android ≤ 9) | Save synced songs |
| `POST_NOTIFICATIONS` | Playback notification (Android 13+) |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Keep playing in the background |
| `RECORD_AUDIO` | Required by Android for the visualizer's audio analysis. Optional |
| `ACCESS_NETWORK_STATE` | Check whether a connection exists before syncing |
| `MODIFY_AUDIO_SETTINGS` | Audio session handling |

## Getting started

### Requirements

- [Android Studio](https://developer.android.com/studio) (a version that supports Android Gradle Plugin 8.5)
- JDK 17
- Android device or emulator with **Android 7.0 (API 24)** or newer

### Build

1. Clone the repository
   ```bash
   git clone https://github.com/DerSchnetzelhold/Musickle.git
   ```
2. Open the project in Android Studio and let Gradle sync
3. Press **Run ▶** to install it on a device or emulator

Or build a debug APK from the terminal:

```bash
gradle assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/`.

## Tech stack

| | |
|---|---|
| Language | Java 17 |
| Min / target SDK | 24 / 34 |
| Build | Gradle 8.7, Android Gradle Plugin 8.5.2 |
| Playback | [AndroidX Media3](https://developer.android.com/media/media3) 1.3.1 (ExoPlayer + MediaSession) |
| UI | AppCompat, Material Components 1.12, RecyclerView |
| Settings | Stored locally with Android SharedPreferences |
| Visualizer UI | Local HTML/JS in a `WebView`, fed by `android.media.audiofx.Visualizer` |

## Project structure

```
app/src/main/
├── java/com/example/musickle/
│   ├── MainActivity.java        # Home, library, navigation and statistics
│   ├── NowPlayingActivity.java  # Full-screen player (WebView bridge, audio analysis)
│   ├── PlaybackService.java     # Background playback (Media3 MediaSessionService)
│   ├── PlayerBar.java           # Home player and library mini player
│   ├── ListeningStats.java      # Local listening history and summaries
│   ├── ListeningChartView.java  # Listening-time graph
│   ├── PlaylistActivity.java    # Playlist details, drag & drop
│   ├── PlaylistStore.java       # Playlist storage
│   ├── Library.java / Song.java # Reading songs from the media library
│   ├── SongMeta.java            # Title, artist, album and cover from audio tags
│   └── Sync*.java               # Cloud sync (settings, UI, logic)
├── assets/nowplaying/index.html # Visualizer interface (based on NowPlaying by Luca.Dev)
└── res/                         # Layouts, icons, purple theme and home artwork
```

## Credits

### Visualizer: NowPlaying by Luca.Dev

The full-screen visualizer interface (`app/src/main/assets/nowplaying/index.html`)
is based on **[NowPlaying](https://github.com/lkohberg/NowPlaying)** by
**Luca.Dev**. Huge thanks for the beautiful design! 🙏

It was adapted for Musickle:

- Removed the Spotify integration, online lyrics and web fonts, so it runs completely offline
- Playback is controlled by Musickle's local player
- Title and cover art are read directly from the audio file
- The spectrum comes from the phone's audio output

More details are in [`NOTICE.md`](NOTICE.md).

### Libraries

- [AndroidX](https://developer.android.com/jetpack/androidx) (AppCompat, RecyclerView, Media3)
- [Material Components for Android](https://github.com/material-components/material-components-android)

## Contributing

Issues are welcome.

1. Open an [issue](https://github.com/DerSchnetzelhold/Musickle/issues) to report a bug or suggest a feature

## License

<!-- TODO: choose a license for Musickle's own code and add a LICENSE file.
     IMPORTANT: the original NowPlaying repository by Luca.Dev has no license file,
     so permission to redistribute the adapted visualizer should be clarified first. -->

*License not decided yet.* The visualizer interface is based on work by Luca.Dev,
see [Credits](#credits) and [`NOTICE.md`](NOTICE.md).

---

<div align="center">
Made by <a href="https://github.com/DerSchnetzelhold">DerSchnetzelhold</a>
</div>
