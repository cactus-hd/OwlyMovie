<div align="center">
  <img src="app/src/main/res/drawable
/owly_logo.webp" alt="Owly Movie logo" width="112" />
  <h1>Owly Movie</h1>
  <p><strong>Discover stories. Build your watchlist. Press play.</strong></p>
  <p>A movie and TV-series discovery app for Android, crafted with Kotlin and Jetpack Compose.</p>
  <p>
    <a href="https://github.com/cactus-hd/OwlyMovie"><img src="https://img.shields.io/github/stars/cactus-hd/OwlyMovie?style=for-the-badge&logo=github&label=STARS" alt="GitHub stars" /></a>
    <a href="https://github.com/cactus-hd/OwlyMovie/network/members"><img src="https://img.shields.io/github/forks/cactus-hd/OwlyMovie?style=for-the-badge&logo=github&label=FORKS" alt="GitHub forks" /></a>
    <img src="https://img.shields.io/badge/PLATFORM-ANDROID-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android" />
    <img src="https://img.shields.io/badge/BUILT%20WITH-KOTLIN-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
    <img src="https://img.shields.io/badge/UI-JETPACK%20COMPOSE-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  </p>
  <p>
    <a href="#features">Features</a> &nbsp;·&nbsp;
    <a href="#screenshots">Screenshots</a> &nbsp;·&nbsp;
    <a href="#tech-stack">Tech stack</a> &nbsp;·&nbsp;
    <a href="#getting-started">Get started</a>
  </p>
</div>

---

## The movie experience, in one place

**Owly Movie** helps you find something worth watching and keep everything you want to see close at hand. Explore a streaming-style catalogue of movies and series, discover titles by genre, dive into detailed information, and save favourites to your personal watchlist.

When a playable source is available, watch it right inside the app. Need to go offline? Owly also supports downloads for compatible streams, with progress controls and offline playback.

## Screenshots

<p align="center">
  <img src="1.jpg" alt="Owly Movie catalogue with movie and series cards" width="30%" />
  &nbsp;
  <img src="2.jpg" alt="Owly Movie title details screen for The Shawshank Redemption" width="30%" />
  &nbsp;
  <img src="3.jpg" alt="Owly Movie title details screen for The Silence of the Lambs" width="30%" />
</p>

<p align="center">
  <sub><strong>Discover</strong> — browse the catalogue</sub>
  &nbsp;&nbsp;·&nbsp;&nbsp;
  <sub><strong>Explore</strong> — read title details</sub>
  &nbsp;&nbsp;·&nbsp;&nbsp;
  <sub><strong>Choose</strong> — find your next watch</sub>
</p>

## Features

| Discover | Keep track |
|:--|:--|
| Browse movies and series in a paginated catalogue with genre-based rows. | Save titles to a personal, locally stored watchlist. |
| Explore the rotating **OWLY PICK** carousel featuring five selected titles. | Search titles, filter by genre, and sort by IMDb rating. |

| Go deeper | Sit back and watch |
|:--|:--|
| Open redesigned title pages with artwork, synopsis, metadata, cast, and related media. | Play available movie and episode sources with AndroidX Media3. |
| Browse seasons and episodes for series. | Switch available source quality, change playback speed, seek, mute, and use landscape playback. |
| Switch between light and dark themes. | Enable or disable embedded subtitles when the selected stream exposes them. |

### Offline downloads

- Download compatible **MP4, HLS, and DASH** sources for offline playback inside Owly.
- Choose from the quality options supplied by each title's available sources.
- Track download progress through notifications, and pause, resume, retry, or remove downloads.
- Completed single-file MP4 downloads are also exported to the public `Downloads/Owly Movie` folder.
- HLS and DASH downloads remain in Owly's private offline storage; they are not repackaged as standalone MP4 files.

## Tech stack

| Area | Technologies |
|:--|:--|
| Language | Kotlin |
| UI | Jetpack Compose, Material 3, Material Icons Extended |
| Navigation & state | Navigation Compose, Lifecycle ViewModel |
| Images & motion | Coil, Lottie Compose |
| Networking | Retrofit, OkHttp, Gson |
| Playback | AndroidX Media3 / ExoPlayer, Media3 UI, HLS, DASH |
| Background work | AndroidX WorkManager |

## Requirements

- **Android 13 (API 33) or newer**
- Android Studio with the Android SDK required by the project
- Internet access for catalogue and streaming-source requests

## Getting started

### 1. Clone the repository

```bash
git clone https://github.com/cactus-hd/OwlyMovie.git
cd OwlyMovie
```

### 2. Open the project

Open the repository's root folder in Android Studio and allow Gradle to sync the project and download its dependencies.

### 3. Run the app

Select the `app` run configuration, choose an Android 13+ device or emulator, and press **Run**.

### Build from the terminal

```bash
# macOS / Linux
./gradlew :app:assembleDebug

# Windows
gradlew.bat :app:assembleDebug
```

The debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Playback and download notes

Owly's catalogue and playback availability depend on the media sources returned by the upstream **CCloud** service. The app can only offer the source URLs and quality options that are available for a title.

Download support is subject to the stream format and access requirements:

- Clear, non-DRM progressive MP4, HLS, and DASH sources are supported by Media3 when the source is accessible.
- DRM-protected streams and sources that require undisclosed authentication headers may not be downloadable.
- Owly's private offline cache is removed when the app is uninstalled.
- Public MP4 exports in `Downloads/Owly Movie` are user files and remain there until deleted.
- Subtitle controls apply to embedded subtitle tracks exposed by the selected stream.

## Credits

Owly Movie builds on and adapts parts of the open-source [CCloud](https://github.com/code3-dev/CCloud) project. Thanks to its authors and contributors for the streaming foundation.

The interface uses Google's **Material Icons Extended** library with the rounded icon style. See [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) for third-party license details.

## Contributing

Ideas, bug reports, and improvements are welcome. Open an [issue](https://github.com/cactus-hd/OwlyMovie/issues) to report a problem or suggest an enhancement, or submit a pull request with a clear description of the change.

---

<div align="center">
  <sub>Made for movie lovers, powered by Kotlin.</sub>
  <br />
  <sub>⭐ If Owly Movie is useful to you, consider giving the repository a star.</sub>
</div>
