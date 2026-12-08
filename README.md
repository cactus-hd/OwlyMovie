# Owly Movie

![Android](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)
![Media3](https://img.shields.io/badge/Playback-AndroidX%20Media3-34A853)

**Owly Movie** is an Android movie and TV-series discovery and streaming app built with Kotlin and Jetpack Compose.

## Features

- Browse movies and series with paginated loading and genre-based rows
- Horizontally swipeable **OWLY PICK** carousel with five featured titles and automatic rotation
- Search, genre filters, IMDb sorting, and a local watchlist
- Redesigned title details with compact facts, overview, and season/episode browsing
- Media3 playback with available source-quality switching, playback speed, seeking, mute, and landscape mode
- In-app offline downloads for supported progressive MP4, HLS, and DASH sources, with quality selection, progress, notifications, pause/resume, retry, removal, and offline playback
- Automatic export of completed single-file MP4 downloads to the public `Downloads/Owly Movie` folder, with a separate copy-progress notification
- Enable or disable embedded subtitle tracks when the selected stream provides them
- Light and dark themes with theme-aware colors
- Custom Owly launcher, splash, and in-app branding
- Material Icons Extended (rounded style)
- Promotional catalogue entries with an IMDb score of 10/10 are filtered out across catalogue, search, and saved items

## Tech stack

- Kotlin
- Jetpack Compose and Material 3
- Navigation Compose and Lifecycle ViewModel
- Coil image loading
- OkHttp, Retrofit, and Gson
- AndroidX Media3 ExoPlayer, HLS, and DASH
- AndroidX WorkManager for reliable public-download exports
- Lottie Compose

## Requirements

- Android 13 (API 33) or newer
- Android Studio with a compatible Android Gradle Plugin and Android SDK

## Build

1. Clone the repository.
2. Open the project root in Android Studio.
3. Sync Gradle.
4. Run the `app` configuration on a device or emulator.

Playback and downloads depend on the media sources returned by the upstream CCloud service. Download quality choices are limited to source URLs supplied for each title. Clear, non-DRM progressive, HLS, and DASH streams are supported by Media3; DRM-protected sources or sources requiring undisclosed authentication headers may not be downloadable. Owly's private offline cache is removed when the app is uninstalled. Public MP4 copies in the Downloads folder are user files and remain until the user deletes them. Subtitle controls apply to embedded tracks exposed by the stream.

## Credits

Owly Movie builds on the open-source [CCloud](https://github.com/code3-dev/CCloud) project. Thank you to its authors and contributors for the streaming foundation. The interface uses Google Material Icons Extended with the rounded icon style.

See [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) for third-party license details.

## Offline downloads

Owly keeps completed Media3 downloads in its private offline cache so movies and adaptive HLS/DASH streams can be played inside the app. When a completed source is a single-file MP4, Owly also creates a user-accessible copy in `Downloads/Owly Movie` through Android MediaStore. A foreground WorkManager task copies the completed cached bytes, reports copy progress, and removes incomplete public files if the operation fails or is interrupted. The public MP4 copy can be opened with another video player. HLS and DASH downloads remain available offline in Owly because their segmented stream data is not a single standalone MP4 file and cannot be honestly exported as one `.mp4` file.
