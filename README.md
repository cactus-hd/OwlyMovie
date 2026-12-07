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
- Enable or disable embedded subtitle tracks when the selected stream provides them
- Light and dark themes with theme-aware colors
- Custom Owly launcher, splash, and in-app branding
- Lightweight outline icons from Feather Icons for Compose
- Promotional catalogue entries with an IMDb score of 10/10 are filtered out across catalogue, search, and saved items

## Tech stack

- Kotlin
- Jetpack Compose and Material 3
- Navigation Compose and Lifecycle ViewModel
- Coil image loading
- OkHttp, Retrofit, and Gson
- AndroidX Media3 ExoPlayer, HLS, and DASH
- Lottie Compose
- [Compose Icons — Feather](https://github.com/ardasoyturk/compose-icons)

## Requirements

- Android 13 (API 33) or newer
- Android Studio with a compatible Android Gradle Plugin and Android SDK

## Build

1. Clone the repository.
2. Open the project root in Android Studio.
3. Sync Gradle.
4. Run the `app` configuration on a device or emulator.

Playback depends on the media sources returned by the upstream CCloud service. Quality options are limited to sources supplied for each title; subtitle controls apply to embedded tracks exposed by the stream.

## Credits

Owly Movie builds on the open-source [CCloud](https://github.com/code3-dev/CCloud) project. Thank you to its authors and contributors for the streaming foundation. The app also uses the Feather icon pack from [Compose Icons](https://github.com/ardasoyturk/compose-icons).

See [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) for third-party license details.
